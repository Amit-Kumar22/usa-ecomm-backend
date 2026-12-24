package com.biharibazaar.api.user;

import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.ApiClient;
import com.biharibazaar.api.support.CatalogFixtures;
import com.biharibazaar.api.support.CheckoutFixtures;
import com.biharibazaar.api.user.verification.AddressGateway;
import com.biharibazaar.api.user.verification.AddressCheckUnavailableException;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AddressVerificationIT extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    private String admin;
    private String customer;

    @BeforeEach
    void setUp() {
        admin = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        CheckoutFixtures shop = new CheckoutFixtures(api, new CatalogFixtures(api, restTemplate, jdbc, admin), admin);
        customer = shop.customer();
    }

    @AfterEach
    void switchOff() {
        api.put("/api/v1/admin/address-verification/settings", Map.of("enabled", false, "requireDeliverable", false),
                admin);
        reset(uspsGateway);
    }

    @Test
    void offByDefaultAddressesAreSavedUnchecked() {
        assertThat(api.get("/api/v1/admin/address-verification/settings", admin).json().path("active").asBoolean())
                .isFalse();
        ApiClient.Response saved = save(street(), null, "08817");
        assertThat(saved.status()).as(saved.raw()).isEqualTo(201);
        assertThat(saved.json().path("verificationStatus").asText()).isEqualTo("NOT_CHECKED");
        assertThat(api.get("/api/v1/public/zip/10001", null).json().path("found").asBoolean()).isFalse();
        verify(uspsGateway, never()).standardize(any());
    }

    @Test
    void verifiedAddressGetsSuggestionAndZipPlus4() {
        turnOn(false);
        String street = street();
        when(uspsGateway.standardize(argThat(q -> q != null && q.line1().equals(street)))).thenReturn(found(
                street.toUpperCase().replace("STREET", "ST"), null, "Y", true));

        JsonNode check = api.post("/api/v1/me/addresses/verify", lines(street, null, "08817"), customer).json();
        assertThat(check.path("status").asText()).isEqualTo("VERIFIED");
        assertThat(check.path("changed").asBoolean()).isTrue();
        assertThat(check.path("suggested").path("zip").asText()).isEqualTo("08817-1234");
        assertThat(check.path("business").asBoolean()).isTrue();

        ApiClient.Response saved = save(street, null, "08817");
        assertThat(saved.status()).as(saved.raw()).isEqualTo(201);
        assertThat(saved.json().path("verificationStatus").asText()).isEqualTo("VERIFIED");
        assertThat(saved.json().path("zip").asText()).isEqualTo("08817-1234");
        assertThat(saved.json().path("line1").asText()).isEqualTo(street);
        assertThat(saved.json().path("verificationNotes").asText()).contains("Business address");
        // verify + save made one USPS call thanks to the cache
        verify(uspsGateway, org.mockito.Mockito.times(1)).standardize(any());
    }

    @Test
    void missingUnitIsSavedUnlessTheAdminRequiresDeliverable() {
        turnOn(false);
        String street = street();
        when(uspsGateway.standardize(argThat(q -> q != null && q.line1().equals(street)))).thenReturn(found(
                street.toUpperCase(), null, "D", false));
        assertThat(save(street, null, "08817").json().path("verificationStatus").asText()).isEqualTo("NEEDS_UNIT");

        turnOn(true);
        assertThat(api.post("/api/v1/me/addresses/verify", lines(street, null, "08817"), customer).json()
                .path("wouldBeRejected").asBoolean()).isTrue();
        ApiClient.Response refused = save(street, null, "08817");
        assertThat(refused.status()).as(refused.raw()).isEqualTo(400);
        assertThat(refused.json().path("fieldErrors").get(0).path("field").asText()).isEqualTo("line2");
        assertThat(refused.json().path("fieldErrors").get(0).path("code").asText()).isEqualTo("UspsNeedsUnit");
    }

    @Test
    void uspsDownNeverBlocksTheCustomer() {
        turnOn(true);
        String street = street();
        when(uspsGateway.standardize(argThat(q -> q != null && q.line1().equals(street))))
                .thenThrow(new AddressCheckUnavailableException("USPS answered HTTP 503", false));
        ApiClient.Response saved = save(street, null, "08817");
        assertThat(saved.status()).as(saved.raw()).isEqualTo(201);
        assertThat(saved.json().path("verificationStatus").asText()).isEqualTo("UNAVAILABLE");
    }

    @Test
    void zipLookupAndAdminTools() {
        turnOn(false);
        when(uspsGateway.cityState("10001")).thenReturn(Optional.of(new AddressGateway.CityState("NEW YORK", "NY", "10001")));
        when(uspsGateway.cityState("00000")).thenReturn(Optional.empty());
        JsonNode zip = api.get("/api/v1/public/zip/10001", null).json();
        assertThat(zip.path("found").asBoolean()).isTrue();
        assertThat(zip.path("city").asText()).isEqualTo("NEW YORK");
        assertThat(zip.path("state").asText()).isEqualTo("NY");
        assertThat(api.get("/api/v1/public/zip/00000", null).json().path("found").asBoolean()).isFalse();
        assertThat(api.get("/api/v1/public/zip/123", null).status()).isEqualTo(400);

        JsonNode settings = api.get("/api/v1/admin/address-verification/settings", admin).json();
        assertThat(settings.path("providerConfigured").asBoolean()).isTrue();
        assertThat(settings.path("provider").asText()).isEqualTo("Smarty");
        assertThat(settings.path("active").asBoolean()).isTrue();
        JsonNode test = api.post("/api/v1/admin/address-verification/test", null, admin).json();
        assertThat(test.path("ok").asBoolean()).as(test.toString()).isTrue();
        assertThat(test.path("message").asText()).contains("Smarty").contains("NEW YORK");
        assertThat(api.put("/api/v1/admin/address-verification/settings",
                Map.of("enabled", true, "requireDeliverable", true), customer).status()).isEqualTo(403);
    }

    private void turnOn(boolean requireDeliverable) {
        when(uspsGateway.isConfigured()).thenReturn(true);
        when(uspsGateway.providerName()).thenReturn("Smarty");
        ApiClient.Response r = api.put("/api/v1/admin/address-verification/settings",
                Map.of("enabled", true, "requireDeliverable", requireDeliverable), admin);
        assertThat(r.status()).as(r.raw()).isEqualTo(200);
    }

    private static String street() {
        return (100 + (int) (Math.random() * 9000)) + " " + CatalogFixtures.unique("Oak").replaceAll("[^A-Za-z]", "")
                + " Street";
    }

    private static AddressGateway.Result found(String line1, String line2, String dpv, boolean business) {
        return new AddressGateway.Result(true, new AddressGateway.StandardAddress(line1, line2, "EDISON", "NJ", "08817", "1234"),
                dpv, business, false, false, List.of());
    }

    private static Map<String, Object> lines(String line1, String line2, String zip) {
        Map<String, Object> body = new HashMap<>(Map.of("line1", line1, "city", "Edison", "state", "NJ", "zip", zip));
        if (line2 != null) {
            body.put("line2", line2);
        }
        return body;
    }

    private ApiClient.Response save(String line1, String line2, String zip) {
        Map<String, Object> body = lines(line1, line2, zip);
        body.putAll(Map.of("addressType", "HOME", "fullName", "Test Buyer", "phone", "+12015550123"));
        return api.post("/api/v1/me/addresses", body, customer);
    }
}
