package com.biharibazaar.api.notification;

import com.biharibazaar.api.auth.config.AuthProperties;
import com.biharibazaar.api.notification.service.UnsubscribeTokens;
import com.biharibazaar.api.security.TokenHasher;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class UnsubscribeTokensTest {

    private static final String USER = "6f1d2c3b-4a59-4e6f-8a7b-9c0d1e2f3a4b";

    private final UnsubscribeTokens tokens = new UnsubscribeTokens(hasher("h".repeat(32)));

    @Test
    void issuedTokenNamesItsUser() {
        assertThat(tokens.verify(tokens.issue(USER))).contains(USER);
    }

    @Test
    void forgedOrMalformedTokensAreRejected() {
        String token = tokens.issue(USER);
        String otherUser = "00000000-0000-4000-8000-000000000000";
        assertThat(tokens.verify(otherUser + token.substring(36))).isEmpty();
        char last = token.charAt(token.length() - 1);
        assertThat(tokens.verify(token.substring(0, token.length() - 1) + (last == '0' ? '1' : '0'))).isEmpty();
        assertThat(tokens.verify("not-a-token")).isEmpty();
        assertThat(tokens.verify(null)).isEmpty();
        assertThat(new UnsubscribeTokens(hasher("k".repeat(32))).verify(token)).isEmpty();
    }

    private static TokenHasher hasher(String secret) {
        return new TokenHasher(new AuthProperties(
                new AuthProperties.Jwt("j".repeat(32), "test", Duration.ofMinutes(15)),
                secret, Duration.ofDays(30), Duration.ofMinutes(30), Duration.ofHours(72),
                new AuthProperties.Otp(Duration.ofMinutes(10), 5, Duration.ofSeconds(60), 5),
                new AuthProperties.Lockout(5, Duration.ofMinutes(15)),
                new AuthProperties.Google(List.of(), "https://example.invalid/jwks", List.of("issuer")),
                new AuthProperties.BootstrapAdmin(null, null, "Admin")));
    }
}
