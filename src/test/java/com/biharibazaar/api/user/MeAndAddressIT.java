package com.biharibazaar.api.user;

import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.ApiClient;
import com.biharibazaar.api.support.ApiClient.Response;
import com.biharibazaar.api.support.ApiClient.Tokens;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MeAndAddressIT extends AbstractIntegrationTest {

    @Test
    void updatesProfileAndMarketingConsent() {
        Tokens session = api.registerVerified(ApiClient.uniqueEmail("profile"));

        Response updated = api.put("/api/v1/me", Map.of("fullName", "  Asha Kumari ", "phone", "+919876543210"),
                session.accessToken());
        assertThat(updated.status()).isEqualTo(200);
        assertThat(updated.json().path("fullName").asText()).isEqualTo("Asha Kumari");

        Response consent = api.put("/api/v1/me/marketing-consent", Map.of("optIn", true), session.accessToken());
        assertThat(consent.json().path("marketingOptIn").asBoolean()).isTrue();

        Response badPhone = api.put("/api/v1/me", Map.of("fullName", "A", "phone", "12345"), session.accessToken());
        assertThat(badPhone.status()).isEqualTo(400);
    }

    @Test
    void addressBookCrudWithSingleDefault() {
        Tokens session = api.registerVerified(ApiClient.uniqueEmail("addr"));
        String token = session.accessToken();

        Response first = api.post("/api/v1/me/addresses", address("Home", "94043", "ca", null), token);
        assertThat(first.status()).as(first.raw()).isEqualTo(201);
        assertThat(first.json().path("defaultAddress").asBoolean()).isTrue();
        assertThat(first.json().path("state").asText()).isEqualTo("CA");
        assertThat(first.json().path("country").asText()).isEqualTo("US");
        String firstId = first.json().path("publicId").asText();

        Response second = api.post("/api/v1/me/addresses", address("Work", "100011234", "NY", true), token);
        assertThat(second.status()).isEqualTo(201);
        assertThat(second.json().path("zip").asText()).isEqualTo("10001-1234");
        String secondId = second.json().path("publicId").asText();

        JsonNode list = api.get("/api/v1/me/addresses", token).json();
        assertThat(list).hasSize(2);
        assertThat(list.get(0).path("publicId").asText()).isEqualTo(secondId);
        assertThat(list.get(1).path("defaultAddress").asBoolean()).isFalse();

        Response madeDefault = api.post("/api/v1/me/addresses/" + firstId + "/default", null, token);
        assertThat(madeDefault.json().path("defaultAddress").asBoolean()).isTrue();

        Response updated = api.put("/api/v1/me/addresses/" + secondId, address("Office", "10001", "NY", null), token);
        assertThat(updated.status()).isEqualTo(200);
        assertThat(updated.json().path("line1").asText()).isEqualTo("Office 1 Main St");

        assertThat(api.delete("/api/v1/me/addresses/" + firstId, token).status()).isEqualTo(204);
        JsonNode afterDelete = api.get("/api/v1/me/addresses", token).json();
        assertThat(afterDelete).hasSize(1);
        assertThat(afterDelete.get(0).path("defaultAddress").asBoolean()).isTrue();
        assertThat(api.get("/api/v1/me/addresses/" + firstId, token).status()).isEqualTo(404);
    }

    @Test
    void rejectsInvalidAndUndeliverableAddresses() {
        String token = api.registerVerified(ApiClient.uniqueEmail("badaddr")).accessToken();

        Response unknownState = api.post("/api/v1/me/addresses", address("Home", "94043", "ZZ", null), token);
        assertThat(unknownState.status()).isEqualTo(400);
        assertThat(unknownState.json().path("fieldErrors").get(0).path("field").asText()).isEqualTo("state");

        Response territory = api.post("/api/v1/me/addresses", address("Home", "00901", "PR", null), token);
        assertThat(territory.status()).isEqualTo(400);
        assertThat(territory.json().path("fieldErrors").get(0).path("code").asText()).isEqualTo("Shippable");

        Map<String, Object> poBox = address("Home", "94043", "CA", null);
        poBox.put("line1", "P.O. Box 123");
        Response poBoxResponse = api.post("/api/v1/me/addresses", poBox, token);
        assertThat(poBoxResponse.status()).isEqualTo(400);
        assertThat(poBoxResponse.json().path("fieldErrors").get(0).path("code").asText()).isEqualTo("PoBox");

        Response badZip = api.post("/api/v1/me/addresses", address("Home", "9404", "CA", null), token);
        assertThat(badZip.status()).isEqualTo(400);
        assertThat(badZip.json().path("fieldErrors").get(0).path("field").asText()).isEqualTo("zip");
    }

    @Test
    void cannotReadAnotherUsersAddress() {
        String owner = api.registerVerified(ApiClient.uniqueEmail("owner")).accessToken();
        String other = api.registerVerified(ApiClient.uniqueEmail("other")).accessToken();
        String addressId = api.post("/api/v1/me/addresses", address("Home", "94043", "CA", null), owner)
                .json().path("publicId").asText();

        assertThat(api.get("/api/v1/me/addresses/" + addressId, other).status()).isEqualTo(404);
        assertThat(api.delete("/api/v1/me/addresses/" + addressId, other).status()).isEqualTo(404);
    }

    @Test
    void accountDeletionAnonymisesAndEndsSessions() {
        String email = ApiClient.uniqueEmail("delete");
        Tokens session = api.registerVerified(email);
        api.post("/api/v1/me/addresses", address("Home", "94043", "CA", null), session.accessToken());

        Response wrong = api.post("/api/v1/me/account-deletion", Map.of("currentPassword", "Wrong!Passw0rd"),
                session.accessToken());
        assertThat(wrong.status()).isEqualTo(422);

        Response deleted = api.post("/api/v1/me/account-deletion", Map.of("currentPassword", ApiClient.PASSWORD),
                session.accessToken());
        assertThat(deleted.status()).isEqualTo(204);

        assertThat(api.get("/api/v1/me", session.accessToken()).status()).isEqualTo(401);
        assertThat(api.post("/api/v1/auth/refresh", Map.of("refreshToken", session.refreshToken())).status()).isEqualTo(401);
        assertThat(api.post("/api/v1/auth/login", Map.of("email", email, "password", ApiClient.PASSWORD)).status())
                .isEqualTo(401);

        Response reRegister = api.post("/api/v1/auth/register",
                Map.of("email", email, "password", ApiClient.PASSWORD, "fullName", "Back Again"));
        assertThat(reRegister.status()).isEqualTo(201);
    }

    @Test
    void usStatesArePublic() {
        Response states = api.get("/api/v1/public/us-states", null);
        assertThat(states.status()).isEqualTo(200);
        assertThat(states.json()).hasSize(59);
        assertThat(states.header("Cache-Control")).contains("max-age=3600");
    }

    private static Map<String, Object> address(String label, String zip, String state, Boolean makeDefault) {
        Map<String, Object> body = new HashMap<>();
        body.put("addressType", "HOME");
        body.put("fullName", "Asha  Kumari");
        body.put("phone", "+14155550123");
        body.put("line1", label + " 1 Main St");
        body.put("city", "Springfield");
        body.put("state", state);
        body.put("zip", zip);
        if (makeDefault != null) {
            body.put("defaultAddress", makeDefault);
        }
        return body;
    }
}
