package com.biharibazaar.api.user.service;

import com.biharibazaar.api.common.error.FieldErrorItem;
import com.biharibazaar.api.common.validation.ValidationPatterns;
import com.biharibazaar.api.user.domain.Address;
import com.biharibazaar.api.user.domain.UsState;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Local, strict format validation:
 * <ul>
 *     <li>State must be a known USPS code we currently ship to.</li>
 *     <li>ZIP must be 5 digits or ZIP+4; stored as {@code 12345} or {@code 12345-6789}.</li>
 *     <li>Phone must be a US number in E.164.</li>
 *     <li>PO boxes are rejected: international express couriers (DHL, FedEx, Aramex) cannot deliver to them.</li>
 *     <li>City may contain only letters, spaces, periods, apostrophes and hyphens.</li>
 * </ul>
 * Text fields are trimmed and internal whitespace collapsed; the state is upper-cased.
 */
@Service
@RequiredArgsConstructor
public class StrictFormatAddressValidationService implements AddressValidationService {

    private static final Pattern ZIP = Pattern.compile(ValidationPatterns.US_ZIP);
    private static final Pattern US_PHONE = Pattern.compile(ValidationPatterns.US_E164_PHONE);
    private static final Pattern CITY = Pattern.compile("^[\\p{L} .'-]+$");
    private static final Pattern PO_BOX = Pattern.compile(
            "(?i)\\b(p\\.?\\s*o\\.?\\s*box|post\\s+office\\s+box|p\\.?\\s*o\\.?\\s*b\\.?\\s+\\d)");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private final UsStateDirectory usStateDirectory;

    @Override
    public AddressValidationResult validate(AddressCandidate candidate) {
        List<FieldErrorItem> errors = new ArrayList<>();

        String fullName = clean(candidate.fullName());
        String phone = clean(candidate.phone());
        String line1 = clean(candidate.line1());
        String line2 = emptyToNull(clean(candidate.line2()));
        String city = clean(candidate.city());
        String state = Optional.ofNullable(clean(candidate.state())).map(s -> s.toUpperCase(Locale.ROOT)).orElse(null);
        String zip = clean(candidate.zip());

        if (candidate.addressType() == null) {
            errors.add(new FieldErrorItem("addressType", "must not be null", "NotNull"));
        }
        requireText(errors, "fullName", fullName);
        requireText(errors, "line1", line1);
        requireText(errors, "city", city);

        if (phone == null || !US_PHONE.matcher(phone).matches()) {
            errors.add(new FieldErrorItem("phone", "must be a US phone number in E.164 format, e.g. +14155550123", "Pattern"));
        }
        if (city != null && !city.isEmpty() && !CITY.matcher(city).matches()) {
            errors.add(new FieldErrorItem("city", "contains unsupported characters", "Pattern"));
        }
        if (isPoBox(line1)) {
            errors.add(new FieldErrorItem("line1", "PO boxes are not supported for international courier delivery", "PoBox"));
        }
        if (isPoBox(line2)) {
            errors.add(new FieldErrorItem("line2", "PO boxes are not supported for international courier delivery", "PoBox"));
        }

        Optional<UsState> usState = usStateDirectory.find(state);
        if (usState.isEmpty()) {
            errors.add(new FieldErrorItem("state", "is not a valid US state code", "UsState"));
        } else if (!usState.get().isShippable()) {
            errors.add(new FieldErrorItem("state", "We do not deliver to " + usState.get().getName() + " yet", "Shippable"));
        }

        String normalizedZip = null;
        if (zip == null || !ZIP.matcher(zip).matches()) {
            errors.add(new FieldErrorItem("zip", "must be a 5-digit ZIP or ZIP+4", "Pattern"));
        } else {
            normalizedZip = normalizeZip(zip);
        }

        if (!errors.isEmpty()) {
            return AddressValidationResult.invalid(errors);
        }
        return AddressValidationResult.valid(new Address.AddressDetails(
                candidate.addressType(), fullName, phone, line1, line2, city, state, normalizedZip));
    }

    private static void requireText(List<FieldErrorItem> errors, String field, String value) {
        if (value == null || value.isEmpty()) {
            errors.add(new FieldErrorItem(field, "must not be blank", "NotBlank"));
        }
    }

    private static boolean isPoBox(String line) {
        return line != null && PO_BOX.matcher(line).find();
    }

    private static String normalizeZip(String zip) {
        String digits = zip.replace("-", "");
        return digits.length() == 9 ? digits.substring(0, 5) + "-" + digits.substring(5) : digits;
    }

    private static String clean(String value) {
        return value == null ? null : WHITESPACE.matcher(value.strip()).replaceAll(" ");
    }

    private static String emptyToNull(String value) {
        return value == null || value.isEmpty() ? null : value;
    }
}
