package com.biharibazaar.api.user.verification;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.ClientHttpRequestFactorySettings;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriBuilder;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Smarty US Street Address and US ZIP Code APIs with a secret key. Smarty works from USPS data, so the results
 * mean the same as the USPS API's. The key goes in the query string, so exception messages that could carry the
 * URL are never logged.
 */
@Slf4j
public class SmartyClient implements AddressGateway {

    private static final Map<String, String> FOOTNOTES = Map.of(
            "A#", "Corrected ZIP Code",
            "B#", "Corrected city or state spelling",
            "M#", "Corrected street spelling",
            "N#", "Standardised abbreviations",
            "K#", "Corrected street direction",
            "U#", "Unofficial city name replaced");

    private final RestClient street;
    private final RestClient zipcode;
    private final SmartyProperties properties;

    public SmartyClient(SmartyProperties properties) {
        this(client(properties.streetUrl(), properties), client(properties.zipcodeUrl(), properties), properties);
    }

    SmartyClient(RestClient street, RestClient zipcode, SmartyProperties properties) {
        this.street = street;
        this.zipcode = zipcode;
        this.properties = properties;
    }

    @Override
    public boolean isConfigured() {
        return properties.isConfigured();
    }

    @Override
    public String providerName() {
        return "Smarty";
    }

    @Override
    public String apiUrl() {
        return properties.streetUrl();
    }

    @Override
    public Result standardize(Query query) {
        JsonNode body = get(street, true, uri -> {
            UriBuilder b = auth(uri.path("/street-address"))
                    .queryParam("street", query.line1())
                    .queryParam("candidates", 1)
                    .queryParam("match", "invalid");
            optional(b, "secondary", query.line2());
            optional(b, "city", query.city());
            optional(b, "state", query.state());
            optional(b, "zipcode", query.zip5());
            return b.build();
        });
        if (body == null || !body.isArray() || body.isEmpty()) {
            return Result.notFound();
        }
        JsonNode match = body.get(0);
        JsonNode c = match.path("components");
        JsonNode analysis = match.path("analysis");
        String dpv = dpv(text(analysis, "dpv_match_code"), Objects.toString(text(analysis, "dpv_footnotes"), ""));
        if (dpv == null) {
            return Result.notFound();
        }
        String line1 = join(text(c, "primary_number"), text(c, "street_predirection"), text(c, "street_name"),
                text(c, "street_suffix"), text(c, "street_postdirection"));
        if (line1 == null || text(c, "primary_number") == null) {
            line1 = text(match, "delivery_line_1");
        }
        String unit = text(c, "secondary_number");
        String designator = text(c, "secondary_designator");
        String line2 = unit == null ? null : designator == null ? "# " + unit : designator + " " + unit;
        StandardAddress address = new StandardAddress(line1, line2, text(c, "city_name"),
                text(c, "state_abbreviation"), text(c, "zipcode"), text(c, "plus4_code"));
        if (address.line1() == null || address.zip5() == null) {
            return Result.notFound();
        }
        List<String> notes = new ArrayList<>();
        String footnotes = text(analysis, "footnotes");
        if (footnotes != null) {
            for (String code : footnotes.split("(?<=#)")) {
                Optional.ofNullable(FOOTNOTES.get(code)).ifPresent(notes::add);
            }
        }
        return new Result(true, address, dpv,
                "Commercial".equalsIgnoreCase(text(match.path("metadata"), "rdi")),
                "Y".equalsIgnoreCase(text(analysis, "dpv_vacant")),
                "Y".equalsIgnoreCase(text(analysis, "dpv_cmra")), List.copyOf(notes));
    }

    @Override
    public Optional<CityState> cityState(String zip5) {
        JsonNode body = get(zipcode, false, uri -> auth(uri.path("/lookup")).queryParam("zipcode", zip5).build());
        if (body == null || !body.isArray() || body.isEmpty() || text(body.get(0), "status") != null) {
            return Optional.empty();
        }
        JsonNode result = body.get(0);
        String defaultCity = text(result.path("zipcodes").path(0), "default_city");
        JsonNode chosen = null;
        for (JsonNode cs : result.path("city_states")) {
            if (chosen == null || (defaultCity != null && defaultCity.equalsIgnoreCase(text(cs, "city")))) {
                chosen = cs;
            }
        }
        if (chosen == null || text(chosen, "city") == null) {
            return Optional.empty();
        }
        return Optional.of(new CityState(text(chosen, "city"), text(chosen, "state_abbreviation"), zip5));
    }

    /** Smarty has no separate login step; the test lookup checks the key. */
    @Override
    public void ping() {
        if (!isConfigured()) {
            throw new AddressCheckUnavailableException("Smarty credentials are not set", false);
        }
    }

    /**
     * USPS-style confirmation from Smarty's analysis: Y deliverable, D needs a unit, S unknown unit, null not found.
     * A missing or unknown unit that the address does not need for delivery counts as Y.
     */
    static String dpv(String matchCode, String footnotes) {
        if (matchCode == null) {
            return null;
        }
        return switch (matchCode.toUpperCase(java.util.Locale.ROOT)) {
            case "Y" -> "Y";
            case "D" -> footnotes.contains("N1") ? "D" : "Y";
            case "S" -> footnotes.contains("C1") ? "S" : "Y";
            default -> null;
        };
    }

    private UriBuilder auth(UriBuilder uri) {
        return uri.queryParam("auth-id", properties.authId()).queryParam("auth-token", properties.authToken());
    }

    /**
     * @return the body, or null when Smarty cannot read the input (400/422)
     */
    private JsonNode get(RestClient http, boolean pauseOnQuota, Function<UriBuilder, URI> uri) {
        if (!isConfigured()) {
            throw new AddressCheckUnavailableException("Smarty credentials are not set", false);
        }
        try {
            return http.get().uri(uri).accept(MediaType.APPLICATION_JSON).retrieve().body(JsonNode.class);
        } catch (RestClientResponseException ex) {
            int status = ex.getStatusCode().value();
            if (status == 400 || status == 422) {
                return null;
            }
            if (status == 401 || status == 402 || status == 403) {
                log.warn("Smarty refused the request (HTTP {}): check SMARTY_AUTH_ID/SMARTY_AUTH_TOKEN and that the "
                        + "account has an active plan for this API", status);
                throw new AddressCheckUnavailableException(status == 402
                        ? "Smarty has no active plan for this API (HTTP 402)"
                        : "Smarty refused the credentials (HTTP " + status + ")", pauseOnQuota);
            }
            throw new AddressCheckUnavailableException("Smarty answered HTTP " + status, true);
        } catch (RestClientException ex) {
            throw new AddressCheckUnavailableException("Smarty could not be reached", true);
        }
    }

    private static RestClient client(String baseUrl, SmartyProperties properties) {
        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(ClientHttpRequestFactoryBuilder.jdk().build(ClientHttpRequestFactorySettings.defaults()
                        .withConnectTimeout(properties.connectTimeout())
                        .withReadTimeout(properties.readTimeout())))
                .build();
    }

    private static void optional(UriBuilder b, String name, String value) {
        if (value != null && !value.isBlank()) {
            b.queryParam(name, value);
        }
    }

    private static String join(String... parts) {
        String joined = Stream.of(parts).filter(Objects::nonNull).collect(Collectors.joining(" "));
        return joined.isBlank() ? null : joined;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (value.isMissingNode() || value.isNull()) {
            return null;
        }
        String text = value.asText().strip();
        return text.isEmpty() ? null : text;
    }
}
