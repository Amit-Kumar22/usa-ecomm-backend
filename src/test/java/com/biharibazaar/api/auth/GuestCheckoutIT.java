package com.biharibazaar.api.auth;

import com.biharibazaar.api.auth.google.GoogleIdentity;
import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.ApiClient;
import com.biharibazaar.api.support.ApiClient.Response;
import com.biharibazaar.api.support.ApiClient.Tokens;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.biharibazaar.api.support.ApiClient.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GuestCheckoutIT extends AbstractIntegrationTest {

    @Test
    void newEmailGetsPasswordlessAccountAndCanAddPasswordLater() {
        String email = ApiClient.uniqueEmail("guest");

        Response requested = api.post("/api/v1/auth/email-code",
                Map.of("email", email, "fullName", "Guest Shopper", "marketingOptIn", true));
        assertThat(requested.status()).as(requested.raw()).isEqualTo(202);
        String code = api.capturedSignInCode(email);

        Response wrong = api.post("/api/v1/auth/email-code/verify",
                Map.of("email", email, "code", code.equals("000000") ? "111111" : "000000"));
        assertThat(wrong.status()).isEqualTo(422);
        assertThat(wrong.errorCode()).isEqualTo("INVALID_OTP");

        Response signedIn = api.post("/api/v1/auth/email-code/verify", Map.of("email", email, "code", code));
        assertThat(signedIn.status()).as(signedIn.raw()).isEqualTo(200);
        Tokens session = Tokens.of(signedIn.json());
        verify(notificationService, timeout(2000)).sendWelcome(argThat(r -> r.email().equals(email)));

        Response me = api.get("/api/v1/me", session.accessToken());
        assertThat(me.json().path("status").asText()).isEqualTo("ACTIVE");
        assertThat(me.json().path("fullName").asText()).isEqualTo("Guest Shopper");

        Response noPassword = api.post("/api/v1/auth/login", Map.of("email", email, "password", PASSWORD));
        assertThat(noPassword.status()).isEqualTo(401);

        Response setPassword = api.post("/api/v1/auth/change-password",
                Map.of("newPassword", PASSWORD), session.accessToken());
        assertThat(setPassword.status()).as(setPassword.raw()).isEqualTo(200);
        assertThat(api.login(email, PASSWORD).accessToken()).isNotBlank();
    }

    @Test
    void existingCustomerCanSignInWithCodeAndNameIsKept() {
        String email = ApiClient.uniqueEmail("returning");
        String token = "google-token-" + email;
        when(googleIdTokenVerifier.verify(token)).thenReturn(new GoogleIdentity("sub-" + email, email, true, "Test Customer"));
        assertThat(api.post("/api/v1/auth/google", Map.of("idToken", token)).status()).isEqualTo(200);

        assertThat(api.post("/api/v1/auth/email-code", Map.of("email", email, "fullName", "Someone Else")).status())
                .isEqualTo(202);
        String code = api.capturedSignInCode(email);
        Response signedIn = api.post("/api/v1/auth/email-code/verify", Map.of("email", email, "code", code));
        assertThat(signedIn.status()).as(signedIn.raw()).isEqualTo(200);
        Response me = api.get("/api/v1/me", Tokens.of(signedIn.json()).accessToken());
        assertThat(me.json().path("fullName").asText()).isEqualTo("Test Customer");
        assertThat(api.post("/api/v1/auth/email-code", Map.of("email", email)).status())
                .as("cool-down between codes").isEqualTo(429);
    }

    @Test
    void nameDefaultsToEmailPrefix() {
        String email = ApiClient.uniqueEmail("noname");
        assertThat(api.post("/api/v1/auth/email-code", Map.of("email", email)).status()).isEqualTo(202);
        String code = api.capturedSignInCode(email);
        Tokens session = Tokens.of(api.post("/api/v1/auth/email-code/verify", Map.of("email", email, "code", code)).json());
        assertThat(api.get("/api/v1/me", session.accessToken()).json().path("fullName").asText())
                .isEqualTo(email.substring(0, email.indexOf('@')));
    }

    @Test
    void staffAndUnknownCodesAreRefusedWithoutRevealingAccounts() {
        Response staff = api.post("/api/v1/auth/email-code", Map.of("email", BOOTSTRAP_ADMIN_EMAIL));
        assertThat(staff.status()).isEqualTo(202);
        verify(notificationService, after(500).never()).sendSignInCode(
                argThat(r -> r.email().equals(BOOTSTRAP_ADMIN_EMAIL)), anyString(), any());

        Response staffVerify = api.post("/api/v1/auth/email-code/verify",
                Map.of("email", BOOTSTRAP_ADMIN_EMAIL, "code", "123456"));
        assertThat(staffVerify.status()).isEqualTo(422);
        assertThat(staffVerify.errorCode()).isEqualTo("INVALID_OTP");

        Response unknown = api.post("/api/v1/auth/email-code/verify",
                Map.of("email", ApiClient.uniqueEmail("nobody"), "code", "123456"));
        assertThat(unknown.status()).isEqualTo(422);
        assertThat(unknown.errorCode()).isEqualTo("INVALID_OTP");
    }
}
