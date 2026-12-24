package com.biharibazaar.api.user.verification;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.ClientHttpRequestFactorySettings;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriBuilder;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * USPS Addresses 3.0 over HTTPS with an OAuth client-credentials token (about 8 hours), renewed before it runs
 * out. Never logs the secret, the token or address lines.
 */
@Slf4j
@Component
public class UspsClient implements UspsGateway {

    private final RestClient http;
    private final UspsProperties properties;
    private final Clock clock;
    private volatile Token token;

    @Autowired
    public UspsClient(UspsProperties properties, Clock clock) {
        this(RestClient.builder()
                .baseUrl(properties.apiUrl())
                .requestFactory(ClientHttpRequestFactoryBuilder.jdk().build(ClientHttpRequestFactorySettings.defaults()
                        .withConnectTimeout(properties.connectTimeout())
                        .withReadTimeout(properties.readTimeout())))
                .build(), properties, clock);
    }

    UspsClient(RestClient http, UspsProperties properties, Clock clock) {
        this.http = http;
        this.properties = properties;
        this.clock = clock;
        if (properties.isConfigured()) {
            log.info("USPS address check can use {}", properties.apiUrl());
        }
    }

    @Override
    public boolean isConfigured() {
        return properties.isConfigured();
    }

    @Override
    public Result standardize(Query query) {
        JsonNode body = get(uri -> {
            UriBuilder b = uri.path("/addresses/v3/address").queryParam("streetAddress", query.line1());
            if (query.line2() != null && !query.line2().isBlank()) {
                b.queryParam("secondaryAddress", query.line2());
            }
            if (query.city() != null) {
                b.queryParam("city", query.city());
            }
            if (query.state() != null) {
                b.queryParam("state", query.state());
            }
            if (query.zip5() != null) {
                b.queryParam("ZIPCode", query.zip5());
            }
            return b.build();
        });
        if (body == null) {
            return Result.notFound();
        }
        JsonNode a = body.path("address");
        JsonNode info = body.path("additionalInfo");
        StandardAddress address = new StandardAddress(text(a, "streetAddress"), text(a, "secondaryAddress"),
                text(a, "city"), text(a, "state"), text(a, "ZIPCode"), text(a, "ZIPPlus4"));
        if (address.line1() == null || address.zip5() == null) {
            return Result.notFound();
        }
        List<String> notes = new ArrayList<>();
        for (String list : List.of("corrections", "matches")) {
            body.path(list).forEach(item -> Optional.ofNullable(text(item, "text")).ifPresent(notes::add));
        }
        body.path("warnings").forEach(w -> {
            if (w.isTextual() && !w.asText().isBlank()) {
                notes.add(w.asText());
            }
        });
        return new Result(true, address, text(info, "DPVConfirmation"),
                yes(info, "business") || yes(info, "DPVBusiness"),
                yes(info, "vacant") || yes(info, "DPVVacant"),
                yes(info, "DPVCMRA"), List.copyOf(notes));
    }

    @Override
    public Optional<CityState> cityState(String zip5) {
        JsonNode body = get(uri -> uri.path("/addresses/v3/city-state").queryParam("ZIPCode", zip5).build());
        if (body == null || text(body, "city") == null) {
            return Optional.empty();
        }
        return Optional.of(new CityState(text(body, "city"), text(body, "state"),
                Optional.ofNullable(text(body, "ZIPCode")).orElse(zip5)));
    }

    @Override
    public void ping() {
        token = null;
        accessToken();
    }

    /**
     * @return the body, or null when USPS answers 404 (not found) or 400 (it cannot read the address)
     */
    private JsonNode get(Function<UriBuilder, URI> uri) {
        if (!isConfigured()) {
            throw new UspsUnavailableException("USPS credentials are not set", false);
        }
        for (int attempt = 0; ; attempt++) {
            String bearer = accessToken();
            try {
                return http.get().uri(uri)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer)
                        .accept(MediaType.APPLICATION_JSON)
                        .retrieve()
                        .body(JsonNode.class);
            } catch (RestClientResponseException ex) {
                int status = ex.getStatusCode().value();
                if (status == 404 || status == 400) {
                    return null;
                }
                if (status == 401 && attempt == 0) {
                    token = null;
                    continue;
                }
                if (status == 401 || status == 403) {
                    log.warn("USPS refused the request (HTTP {}); check the app's API products in the USPS portal", status);
                    throw new UspsUnavailableException("USPS refused access (HTTP " + status + ")", true);
                }
                throw new UspsUnavailableException("USPS answered HTTP " + status, true);
            } catch (RestClientException ex) {
                throw new UspsUnavailableException("USPS could not be reached", true);
            }
        }
    }

    private String accessToken() {
        Instant now = clock.instant();
        Token current = token;
        if (current != null && now.isBefore(current.renewAt())) {
            return current.value();
        }
        synchronized (this) {
            current = token;
            if (current != null && now.isBefore(current.renewAt())) {
                return current.value();
            }
            JsonNode body;
            try {
                body = http.post().uri("/oauth2/v3/token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .body(Map.of("grant_type", "client_credentials",
                                "client_id", properties.clientId(),
                                "client_secret", properties.clientSecret()))
                        .retrieve()
                        .body(JsonNode.class);
            } catch (RestClientResponseException ex) {
                int status = ex.getStatusCode().value();
                if (status == 400 || status == 401) {
                    log.warn("USPS refused the client credentials (HTTP {}); check USPS_CLIENT_ID and USPS_CLIENT_SECRET",
                            status);
                    throw new UspsUnavailableException("USPS refused the credentials", true);
                }
                throw new UspsUnavailableException("USPS token request answered HTTP " + status, true);
            } catch (RestClientException ex) {
                throw new UspsUnavailableException("USPS could not be reached", true);
            }
            String value = body == null ? null : text(body, "access_token");
            if (value == null) {
                throw new UspsUnavailableException("USPS sent no access token", true);
            }
            long lifetime = Math.max(60, body.path("expires_in").asLong(3600));
            long renewAfter = Math.max(lifetime - 300, lifetime / 2);
            token = new Token(value, now.plusSeconds(renewAfter));
            return value;
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (value.isMissingNode() || value.isNull()) {
            return null;
        }
        String text = value.asText().strip();
        return text.isEmpty() ? null : text;
    }

    private static boolean yes(JsonNode node, String field) {
        return "Y".equalsIgnoreCase(text(node, field));
    }

    private record Token(String value, Instant renewAt) {

        @Override
        public String toString() {
            return "Token[renewAt=" + renewAt + "]";
        }
    }
}
