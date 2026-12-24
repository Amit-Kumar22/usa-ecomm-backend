package com.biharibazaar.api.user.verification;

import com.biharibazaar.api.common.error.FieldErrorItem;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.user.domain.Address;
import com.biharibazaar.api.user.domain.AddressCheckStatus;
import com.biharibazaar.api.user.domain.AddressVerificationSettings;
import com.biharibazaar.api.user.dto.AddressVerificationResponse;
import com.biharibazaar.api.user.dto.AddressVerificationSettingsRequest;
import com.biharibazaar.api.user.dto.AddressVerificationSettingsResponse;
import com.biharibazaar.api.user.dto.AddressVerifyRequest;
import com.biharibazaar.api.user.dto.UspsTestResponse;
import com.biharibazaar.api.user.dto.ZipLookupResponse;
import com.biharibazaar.api.user.repository.AddressVerificationSettingsRepository;
import com.biharibazaar.api.user.service.UsStateDirectory;
import com.biharibazaar.api.user.domain.UsState;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Checks US addresses (USPS data, through USPS or Smarty) when the admin has turned it on and the server has
 * credentials for one of them. Results are
 * cached for an hour (ZIP lookups for a week) to save the USPS quota. When USPS cannot answer, addresses are
 * accepted as UNAVAILABLE and the shop never blocks a customer for it.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AddressVerifier {

    private static final Duration BACK_OFF = Duration.ofSeconds(60);
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern NOT_ALNUM = Pattern.compile("[^A-Z0-9 ]");
    private static final int NOTES_MAX = 255;

    private final AddressGateway usps;
    private final AddressVerificationSettingsRepository settingsRepository;
    private final UsStateDirectory states;
    private final Clock clock;

    private final Cache<String, Check> checks = Caffeine.newBuilder()
            .maximumSize(10_000).expireAfterWrite(Duration.ofHours(1)).build();
    private final Cache<String, Optional<AddressGateway.CityState>> zips = Caffeine.newBuilder()
            .maximumSize(50_000).expireAfterWrite(Duration.ofDays(7)).build();
    private volatile Instant pausedUntil = Instant.EPOCH;

    /** What USPS said about one address. */
    public record Check(AddressCheckStatus status, AddressGateway.StandardAddress suggestion, boolean business,
                        boolean vacant, boolean privateMailbox, List<String> notes) {

        static Check of(AddressCheckStatus status) {
            return new Check(status, null, false, false, false, List.of());
        }

        /** Notes to keep on the address. */
        public String summary() {
            List<String> parts = new ArrayList<>();
            if (business) {
                parts.add("Business address");
            }
            if (vacant) {
                parts.add("USPS marks it vacant");
            }
            if (privateMailbox) {
                parts.add("Private mailbox");
            }
            parts.addAll(notes);
            String joined = String.join("; ", parts);
            if (joined.isEmpty()) {
                return null;
            }
            return joined.length() <= NOTES_MAX ? joined : joined.substring(0, NOTES_MAX - 1) + "…";
        }
    }

    // ---- settings ----

    @Transactional(readOnly = true)
    public AddressVerificationSettingsResponse settings() {
        return view(current());
    }

    @Transactional
    public AddressVerificationSettingsResponse updateSettings(AddressVerificationSettingsRequest request,
                                                              String staffId) {
        AddressVerificationSettings settings = current();
        settings.update(request.enabled(), request.requireDeliverable(), staffId, Instant.now(clock));
        settingsRepository.flush();
        log.info("Address check settings changed by {}: enabled={}, requireDeliverable={}", staffId,
                request.enabled(), request.requireDeliverable());
        return view(settings);
    }

    public UspsTestResponse test() {
        if (!usps.isConfigured()) {
            return new UspsTestResponse(false, "No address check service is set on the server: add "
                    + "USPS_CLIENT_ID/USPS_CLIENT_SECRET, or SMARTY_AUTH_ID/SMARTY_AUTH_TOKEN for testing.");
        }
        try {
            usps.ping();
            Optional<AddressGateway.CityState> sample = usps.cityState("10001");
            pausedUntil = Instant.EPOCH;
            if (sample.isEmpty()) {
                return new UspsTestResponse(false, usps.providerName() + " answered, but ZIP 10001 was not found.");
            }
            return new UspsTestResponse(true, "Connected to " + usps.providerName() + " (" + usps.apiUrl() + "). ZIP 10001 = "
                    + sample.map(cs -> cs.city() + ", " + cs.state()).orElse("not found") + ".");
        } catch (AddressCheckUnavailableException ex) {
            return new UspsTestResponse(false, ex.getMessage() + ".");
        }
    }

    // ---- checks ----

    /** Checks an address that already passed the local format rules. */
    public Check check(Address.AddressDetails details) {
        return check(details.line1(), details.line2(), details.city(), details.stateCode(), details.zip());
    }

    /** Refuses the address when the admin requires deliverable addresses and USPS says it is not. */
    public void enforce(Check check) {
        if (!check.status().undeliverable() || !current().isRequireDeliverable()) {
            return;
        }
        FieldErrorItem error = switch (check.status()) {
            case NEEDS_UNIT -> new FieldErrorItem("line2", "This building needs an apartment or suite number.",
                    "UspsNeedsUnit");
            case BAD_UNIT -> new FieldErrorItem("line2", "USPS does not recognise this apartment or suite number.",
                    "UspsBadUnit");
            default -> new FieldErrorItem("line1", "USPS could not find this address. Please check the street, "
                    + "city and ZIP.", "UspsNotFound");
        };
        throw new ValidationException("USPS cannot deliver to this address.", List.of(error));
    }

    /** Adds the ZIP+4 USPS found when the customer typed only the 5-digit ZIP. */
    public Address.AddressDetails withZipPlus4(Address.AddressDetails details, Check check) {
        AddressGateway.StandardAddress s = check.suggestion();
        if (check.status() != AddressCheckStatus.VERIFIED || s == null || s.zip4() == null
                || details.zip().length() != 5 || !details.zip().equals(s.zip5())) {
            return details;
        }
        return new Address.AddressDetails(details.addressType(), details.fullName(), details.phone(), details.line1(),
                details.line2(), details.city(), details.stateCode(), s.zip());
    }

    public AddressVerificationResponse verify(AddressVerifyRequest request) {
        String line1 = clean(request.line1());
        String line2 = emptyToNull(clean(request.line2()));
        String city = clean(request.city());
        String state = clean(request.state()).toUpperCase(Locale.ROOT);
        String zip = clean(request.zip());
        Check check = check(line1, line2, city, state, zip);
        AddressVerificationResponse.Lines entered = new AddressVerificationResponse.Lines(line1, line2, city, state, zip);
        AddressVerificationResponse.Lines suggested = check.suggestion() == null ? null
                : new AddressVerificationResponse.Lines(check.suggestion().line1(), check.suggestion().line2(),
                check.suggestion().city(), check.suggestion().state(), check.suggestion().zip());
        boolean changed = suggested != null && differs(entered, suggested);
        boolean rejected = check.status().undeliverable() && current().isRequireDeliverable();
        return new AddressVerificationResponse(check.status(), message(check.status(), changed), entered, suggested,
                changed, rejected, check.business(), check.vacant(), check.privateMailbox(), check.notes());
    }

    public ZipLookupResponse lookupZip(String zip) {
        if (!active(current())) {
            return new ZipLookupResponse(zip, false, null, null, false);
        }
        Optional<AddressGateway.CityState> found = zips.getIfPresent(zip);
        if (found == null) {
            if (paused()) {
                return new ZipLookupResponse(zip, false, null, null, false);
            }
            try {
                found = usps.cityState(zip);
                zips.put(zip, found);
            } catch (AddressCheckUnavailableException ex) {
                unavailable(ex);
                return new ZipLookupResponse(zip, false, null, null, false);
            }
        }
        return found.map(cs -> new ZipLookupResponse(zip, true, cs.city(), cs.state(),
                        states.find(cs.state()).map(UsState::isShippable).orElse(false)))
                .orElseGet(() -> new ZipLookupResponse(zip, false, null, null, false));
    }

    private Check check(String line1, String line2, String city, String state, String zip) {
        if (!active(current())) {
            return Check.of(AddressCheckStatus.NOT_CHECKED);
        }
        String zip5 = zip == null ? null : zip.substring(0, Math.min(5, zip.length()));
        String key = String.join("|", normal(line1), normal(line2), normal(city), normal(state), Objects.toString(zip5, ""));
        Check cached = checks.getIfPresent(key);
        if (cached != null) {
            return cached;
        }
        if (paused()) {
            return Check.of(AddressCheckStatus.UNAVAILABLE);
        }
        try {
            Check result = toCheck(usps.standardize(new AddressGateway.Query(line1, line2, city, state, zip5)));
            checks.put(key, result);
            log.debug("USPS address check: {}", result.status());
            return result;
        } catch (AddressCheckUnavailableException ex) {
            unavailable(ex);
            return Check.of(AddressCheckStatus.UNAVAILABLE);
        }
    }

    private static Check toCheck(AddressGateway.Result result) {
        if (!result.found()) {
            return Check.of(AddressCheckStatus.NOT_FOUND);
        }
        AddressCheckStatus status = switch (Objects.toString(result.dpv(), "").toUpperCase(Locale.ROOT)) {
            case "Y" -> AddressCheckStatus.VERIFIED;
            case "D" -> AddressCheckStatus.NEEDS_UNIT;
            case "S" -> AddressCheckStatus.BAD_UNIT;
            default -> AddressCheckStatus.NOT_FOUND;
        };
        List<String> notes = result.notes().stream().limit(3).toList();
        return new Check(status, result.address(), result.business(), result.vacant(), result.privateMailbox(), notes);
    }

    private void unavailable(AddressCheckUnavailableException ex) {
        log.warn("USPS address check unavailable: {}", ex.getMessage());
        if (ex.backOff()) {
            pausedUntil = Instant.now(clock).plus(BACK_OFF);
        }
    }

    private boolean paused() {
        return Instant.now(clock).isBefore(pausedUntil);
    }

    private boolean active(AddressVerificationSettings settings) {
        return settings.isEnabled() && usps.isConfigured();
    }

    private AddressVerificationSettings current() {
        return settingsRepository.findById(AddressVerificationSettings.ID).orElseThrow();
    }

    private AddressVerificationSettingsResponse view(AddressVerificationSettings s) {
        return new AddressVerificationSettingsResponse(s.isEnabled(), s.isRequireDeliverable(), usps.providerName(),
                usps.isConfigured(), usps.apiUrl(), active(s), s.getUpdatedAt(), s.getUpdatedBy());
    }

    private static String message(AddressCheckStatus status, boolean changed) {
        return switch (status) {
            case VERIFIED -> changed ? "USPS suggests a corrected address." : "Address verified by USPS.";
            case NEEDS_UNIT -> "This building needs an apartment or suite number.";
            case BAD_UNIT -> "USPS does not recognise this apartment or suite number.";
            case NOT_FOUND -> "USPS could not find this address. Please check the street, city and ZIP.";
            case UNAVAILABLE -> "The address check is unavailable right now. You can still save the address.";
            case NOT_CHECKED -> "The address check is off.";
        };
    }

    private static boolean differs(AddressVerificationResponse.Lines a, AddressVerificationResponse.Lines b) {
        String zipA = a.zip() == null ? "" : a.zip();
        String zipB = b.zip() == null ? "" : b.zip();
        boolean zipDiffers = zipA.length() == 5 ? !zipB.startsWith(zipA) : !zipA.equals(zipB);
        return zipDiffers || !normal(a.line1()).equals(normal(b.line1())) || !normal(a.line2()).equals(normal(b.line2()))
                || !normal(a.city()).equals(normal(b.city())) || !normal(a.state()).equals(normal(b.state()));
    }

    private static String normal(String value) {
        if (value == null) {
            return "";
        }
        String upper = NOT_ALNUM.matcher(value.toUpperCase(Locale.ROOT)).replaceAll(" ");
        return WHITESPACE.matcher(upper.strip()).replaceAll(" ");
    }

    private static String clean(String value) {
        return value == null ? null : WHITESPACE.matcher(value.strip()).replaceAll(" ");
    }

    private static String emptyToNull(String value) {
        return value == null || value.isEmpty() ? null : value;
    }
}
