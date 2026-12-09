package com.biharibazaar.api.auth;

import com.biharibazaar.api.auth.google.GoogleIdentity;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.UnauthorizedException;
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
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthFlowIT extends AbstractIntegrationTest {

    @Test
    void registerVerifyLoginRefreshLogoutFlow() {
        String email = ApiClient.uniqueEmail("flow");

        String code = api.register(email, PASSWORD);
        assertThat(code).matches("\\d{6}");

        Response beforeVerification = api.post("/api/v1/auth/login", Map.of("email", email, "password", PASSWORD));
        assertThat(beforeVerification.status()).isEqualTo(403);
        assertThat(beforeVerification.errorCode()).isEqualTo("EMAIL_NOT_VERIFIED");

        Response verified = api.post("/api/v1/auth/verify-email", Map.of("email", email, "code", code));
        assertThat(verified.status()).as(verified.raw()).isEqualTo(200);
        assertThat(verified.json().path("tokenType").asText()).isEqualTo("Bearer");
        assertThat(verified.json().path("expiresIn").asLong()).isEqualTo(172_800);
        verify(notificationService, timeout(2000)).sendWelcome(any());

        Tokens session = api.login(email, PASSWORD);
        Response me = api.get("/api/v1/me", session.accessToken());
        assertThat(me.status()).isEqualTo(200);
        assertThat(me.json().path("email").asText()).isEqualTo(email);
        assertThat(me.json().path("status").asText()).isEqualTo("ACTIVE");
        assertThat(me.json().path("roles").get(0).asText()).isEqualTo("CUSTOMER");

        Response refreshed = api.post("/api/v1/auth/refresh", Map.of("refreshToken", session.refreshToken()));
        assertThat(refreshed.status()).as(refreshed.raw()).isEqualTo(200);
        String rotated = refreshed.json().path("refreshToken").asText();
        assertThat(rotated).isNotEqualTo(session.refreshToken());
        assertThat(api.get("/api/v1/me", refreshed.json().path("accessToken").asText()).status()).isEqualTo(200);

        assertThat(api.post("/api/v1/auth/logout", Map.of("refreshToken", rotated)).status()).isEqualTo(204);
        Response afterLogout = api.post("/api/v1/auth/refresh", Map.of("refreshToken", rotated));
        assertThat(afterLogout.status()).isEqualTo(401);
        assertThat(afterLogout.errorCode()).isEqualTo("INVALID_TOKEN");
    }

    @Test
    void reusingARotatedRefreshTokenRevokesTheWholeFamily() {
        Tokens session = api.registerVerified(ApiClient.uniqueEmail("reuse"));

        Response first = api.post("/api/v1/auth/refresh", Map.of("refreshToken", session.refreshToken()));
        assertThat(first.status()).isEqualTo(200);
        String successor = first.json().path("refreshToken").asText();

        Response replay = api.post("/api/v1/auth/refresh", Map.of("refreshToken", session.refreshToken()));
        assertThat(replay.status()).isEqualTo(401);
        assertThat(replay.errorCode()).isEqualTo("REFRESH_TOKEN_REUSED");

        Response successorAfterReuse = api.post("/api/v1/auth/refresh", Map.of("refreshToken", successor));
        assertThat(successorAfterReuse.status()).isEqualTo(401);
        assertThat(successorAfterReuse.errorCode()).isEqualTo("REFRESH_TOKEN_REUSED");
    }

    @Test
    void fiveWrongPasswordsLockTheAccount() {
        String email = ApiClient.uniqueEmail("lockout");
        api.registerVerified(email);

        for (int attempt = 1; attempt <= 4; attempt++) {
            Response wrong = api.post("/api/v1/auth/login", Map.of("email", email, "password", "Wrong!Passw0rd"));
            assertThat(wrong.status()).isEqualTo(401);
            assertThat(wrong.errorCode()).isEqualTo("INVALID_CREDENTIALS");
        }
        Response fifth = api.post("/api/v1/auth/login", Map.of("email", email, "password", "Wrong!Passw0rd"));
        assertThat(fifth.status()).isEqualTo(423);
        assertThat(fifth.errorCode()).isEqualTo("ACCOUNT_LOCKED");
        assertThat(fifth.header("Retry-After")).isEqualTo("900");

        Response correctWhileLocked = api.post("/api/v1/auth/login", Map.of("email", email, "password", PASSWORD));
        assertThat(correctWhileLocked.status()).isEqualTo(423);
        assertThat(Integer.parseInt(correctWhileLocked.header("Retry-After"))).isBetween(1, 900);
    }

    @Test
    void unknownEmailAndWrongPasswordLookTheSame() {
        Response unknown = api.post("/api/v1/auth/login",
                Map.of("email", ApiClient.uniqueEmail("nobody"), "password", PASSWORD));
        assertThat(unknown.status()).isEqualTo(401);
        assertThat(unknown.errorCode()).isEqualTo("INVALID_CREDENTIALS");
    }

    @Test
    void wrongOtpCountsAttemptsAndResendHasCooldown() {
        String email = ApiClient.uniqueEmail("otp");
        String code = api.register(email, PASSWORD);
        String wrong = code.equals("000000") ? "111111" : "000000";

        Response first = api.post("/api/v1/auth/verify-email", Map.of("email", email, "code", wrong));
        assertThat(first.status()).isEqualTo(422);
        assertThat(first.errorCode()).isEqualTo("INVALID_OTP");
        assertThat(first.json().path("detail").asText()).contains("4 attempt(s) left");

        Response resend = api.post("/api/v1/auth/resend-otp", Map.of("email", email));
        assertThat(resend.status()).isEqualTo(429);
        assertThat(resend.header("Retry-After")).isNotNull();

        Response unknownResend = api.post("/api/v1/auth/resend-otp", Map.of("email", ApiClient.uniqueEmail("ghost")));
        assertThat(unknownResend.status()).isEqualTo(202);
    }

    @Test
    void duplicateRegistrationIsRejected() {
        String email = ApiClient.uniqueEmail("dup");
        api.register(email, PASSWORD);

        Response again = api.post("/api/v1/auth/register",
                Map.of("email", email.toUpperCase(), "password", PASSWORD, "fullName", "Someone"));
        assertThat(again.status()).isEqualTo(409);
        assertThat(again.errorCode()).isEqualTo("EMAIL_ALREADY_REGISTERED");
    }

    @Test
    void weakPasswordIsRejectedWithFieldError() {
        Response weak = api.post("/api/v1/auth/register",
                Map.of("email", ApiClient.uniqueEmail("weak"), "password", "password", "fullName", "Weak"));
        assertThat(weak.status()).isEqualTo(400);
        assertThat(weak.json().path("fieldErrors").get(0).path("field").asText()).isEqualTo("password");
        assertThat(weak.raw()).doesNotContain("\"password\",\"rejected");
    }

    @Test
    void forgotAndResetPasswordEndsSessionsAndAllowsNewPassword() {
        String email = ApiClient.uniqueEmail("reset");
        Tokens oldSession = api.registerVerified(email);

        assertThat(api.post("/api/v1/auth/forgot-password", Map.of("email", email)).status()).isEqualTo(202);
        String token = api.capturedPasswordResetToken(email);

        String newPassword = "Fresh!Passw0rd9";
        assertThat(api.post("/api/v1/auth/reset-password", Map.of("token", token, "newPassword", newPassword)).status())
                .isEqualTo(204);

        Response reuseLink = api.post("/api/v1/auth/reset-password", Map.of("token", token, "newPassword", newPassword));
        assertThat(reuseLink.status()).isEqualTo(422);
        assertThat(reuseLink.errorCode()).isEqualTo("INVALID_RESET_TOKEN");

        assertThat(api.post("/api/v1/auth/refresh", Map.of("refreshToken", oldSession.refreshToken())).status())
                .isEqualTo(401);
        assertThat(api.post("/api/v1/auth/login", Map.of("email", email, "password", PASSWORD)).status()).isEqualTo(401);
        api.login(email, newPassword);
    }

    @Test
    void changePasswordRequiresCurrentPasswordAndRotatesSessions() {
        String email = ApiClient.uniqueEmail("change");
        Tokens session = api.registerVerified(email);

        Response wrongCurrent = api.post("/api/v1/auth/change-password",
                Map.of("currentPassword", "Wrong!Passw0rd", "newPassword", "Another!Passw0rd1"), session.accessToken());
        assertThat(wrongCurrent.status()).isEqualTo(422);
        assertThat(wrongCurrent.errorCode()).isEqualTo("CURRENT_PASSWORD_INCORRECT");

        Response changed = api.post("/api/v1/auth/change-password",
                Map.of("currentPassword", PASSWORD, "newPassword", "Another!Passw0rd1"), session.accessToken());
        assertThat(changed.status()).as(changed.raw()).isEqualTo(200);
        assertThat(api.post("/api/v1/auth/refresh", Map.of("refreshToken", session.refreshToken())).status())
                .isEqualTo(401);
        assertThat(api.post("/api/v1/auth/refresh",
                Map.of("refreshToken", changed.json().path("refreshToken").asText())).status()).isEqualTo(200);
    }

    @Test
    void logoutAllRevokesEverySession() {
        String email = ApiClient.uniqueEmail("all");
        Tokens first = api.registerVerified(email);
        Tokens second = api.login(email, PASSWORD);

        assertThat(api.post("/api/v1/auth/logout-all", null, second.accessToken()).status()).isEqualTo(204);

        assertThat(api.post("/api/v1/auth/refresh", Map.of("refreshToken", first.refreshToken())).status()).isEqualTo(401);
        assertThat(api.post("/api/v1/auth/refresh", Map.of("refreshToken", second.refreshToken())).status()).isEqualTo(401);
    }

    @Test
    void securedEndpointsReturn401WithoutOrWithBadToken() {
        Response anonymous = api.get("/api/v1/me", null);
        assertThat(anonymous.status()).isEqualTo(401);
        assertThat(anonymous.errorCode()).isEqualTo("AUTHENTICATION_REQUIRED");

        Response garbage = api.get("/api/v1/me", "not-a-jwt");
        assertThat(garbage.status()).isEqualTo(401);
        assertThat(garbage.errorCode()).isEqualTo("INVALID_TOKEN");
        assertThat(garbage.header("WWW-Authenticate")).contains("invalid_token");

        Response logoutAll = api.post("/api/v1/auth/logout-all", null);
        assertThat(logoutAll.status()).isEqualTo(401);
    }

    @Test
    void staleBearerTokenDoesNotBlockLogin() {
        String email = ApiClient.uniqueEmail("stale");
        api.registerVerified(email);

        Response login = api.post("/api/v1/auth/login", Map.of("email", email, "password", PASSWORD), "expired.jwt.value");
        assertThat(login.status()).isEqualTo(200);
    }

    @Test
    void googleSignInCreatesThenReusesAccount() {
        String email = ApiClient.uniqueEmail("google");
        String subject = "google-sub-" + email;
        when(googleIdTokenVerifier.verify("valid-google-token"))
                .thenReturn(new GoogleIdentity(subject, email, true, "Google User"));

        Response first = api.post("/api/v1/auth/google", Map.of("idToken", "valid-google-token"));
        assertThat(first.status()).as(first.raw()).isEqualTo(200);
        Response me = api.get("/api/v1/me", first.json().path("accessToken").asText());
        assertThat(me.json().path("googleLinked").asBoolean()).isTrue();
        assertThat(me.json().path("hasPassword").asBoolean()).isFalse();
        assertThat(me.json().path("emailVerified").asBoolean()).isTrue();

        Response second = api.post("/api/v1/auth/google", Map.of("idToken", "valid-google-token"));
        assertThat(second.status()).isEqualTo(200);
        assertThat(api.get("/api/v1/me", second.json().path("accessToken").asText()).json().path("publicId").asText())
                .isEqualTo(me.json().path("publicId").asText());

        Response passwordLogin = api.post("/api/v1/auth/login", Map.of("email", email, "password", PASSWORD));
        assertThat(passwordLogin.status()).isEqualTo(401);
    }

    @Test
    void googleSignInLinksExistingPasswordAccount() {
        String email = ApiClient.uniqueEmail("link");
        api.registerVerified(email);
        when(googleIdTokenVerifier.verify("link-token"))
                .thenReturn(new GoogleIdentity("google-sub-" + email, email, true, "Linked"));

        Response response = api.post("/api/v1/auth/google", Map.of("idToken", "link-token"));
        assertThat(response.status()).isEqualTo(200);
        Response me = api.get("/api/v1/me", response.json().path("accessToken").asText());
        assertThat(me.json().path("googleLinked").asBoolean()).isTrue();
        assertThat(me.json().path("hasPassword").asBoolean()).isTrue();
    }

    @Test
    void invalidGoogleTokenIs401() {
        when(googleIdTokenVerifier.verify(anyString()))
                .thenThrow(new UnauthorizedException(ErrorCode.INVALID_GOOGLE_TOKEN, "bad"));

        Response response = api.post("/api/v1/auth/google", Map.of("idToken", "forged"));
        assertThat(response.status()).isEqualTo(401);
        assertThat(response.errorCode()).isEqualTo("INVALID_GOOGLE_TOKEN");
    }
}
