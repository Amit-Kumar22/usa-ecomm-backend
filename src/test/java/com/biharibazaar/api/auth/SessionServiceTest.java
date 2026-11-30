package com.biharibazaar.api.auth;

import com.biharibazaar.api.auth.config.AuthProperties;
import com.biharibazaar.api.auth.domain.RefreshToken;
import com.biharibazaar.api.auth.domain.RevocationReason;
import com.biharibazaar.api.auth.dto.AuthTokensResponse;
import com.biharibazaar.api.auth.repository.RefreshTokenRepository;
import com.biharibazaar.api.auth.service.SessionService;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.UnauthorizedException;
import com.biharibazaar.api.common.web.ClientInfo;
import com.biharibazaar.api.security.TokenHasher;
import com.biharibazaar.api.security.jwt.AccessTokenIssuer;
import com.biharibazaar.api.user.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SessionServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-28T10:00:00Z");
    private static final ClientInfo CLIENT = new ClientInfo("203.0.113.7", "JUnit", null);

    private final RefreshTokenRepository repository = mock(RefreshTokenRepository.class);
    private final AccessTokenIssuer accessTokenIssuer = mock(AccessTokenIssuer.class);
    private TokenHasher tokenHasher;
    private SessionService sessionService;
    private User user;

    @BeforeEach
    void setUp() {
        AuthProperties properties = new AuthProperties(
                new AuthProperties.Jwt("j".repeat(32), "test", Duration.ofMinutes(15)),
                "h".repeat(32), Duration.ofDays(30), Duration.ofMinutes(30), Duration.ofHours(72),
                new AuthProperties.Otp(Duration.ofMinutes(10), 5, Duration.ofSeconds(60), 5),
                new AuthProperties.Lockout(5, Duration.ofMinutes(15)),
                new AuthProperties.Google(List.of(), "https://example.invalid/jwks", List.of("issuer")),
                new AuthProperties.BootstrapAdmin(null, null, "Admin"));
        tokenHasher = new TokenHasher(properties);
        sessionService = new SessionService(repository, accessTokenIssuer, tokenHasher, properties,
                Clock.fixed(NOW, ZoneOffset.UTC), event -> {
        });
        user = User.registerWithPassword("a@example.com", "A", null, "hash", false, NOW);
        user.markEmailVerified(NOW);
        when(accessTokenIssuer.issue(anyString(), anyCollection()))
                .thenReturn(new AccessTokenIssuer.IssuedAccessToken("access", NOW.plusSeconds(900)));
        when(repository.save(any(RefreshToken.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void startStoresOnlyTheHashOfTheRefreshToken() {
        AuthTokensResponse tokens = sessionService.start(user, CLIENT);

        assertThat(tokens.refreshToken()).hasSizeGreaterThanOrEqualTo(43);
        assertThat(tokens.refreshTokenExpiresAt()).isEqualTo(NOW.plus(Duration.ofDays(30)));
        verify(repository).save(org.mockito.ArgumentMatchers.argThat(saved ->
                saved.getTokenHash().equals(tokenHasher.hash(tokens.refreshToken()))
                        && !saved.getTokenHash().equals(tokens.refreshToken())));
    }

    @Test
    void rotateRevokesCurrentAndKeepsFamily() {
        RefreshToken current = new RefreshToken(user, "family-1", tokenHasher.hash("raw"), NOW.plusSeconds(60), null, null);
        when(repository.findByTokenHashForUpdate(tokenHasher.hash("raw"))).thenReturn(Optional.of(current));

        AuthTokensResponse next = sessionService.rotate("raw", CLIENT);

        assertThat(current.getRevokedReason()).isEqualTo(RevocationReason.ROTATED);
        assertThat(current.getReplacedBy().getFamilyId()).isEqualTo("family-1");
        assertThat(next.refreshToken()).isNotEqualTo("raw");
    }

    @Test
    void reuseOfRotatedTokenRevokesFamily() {
        RefreshToken rotated = new RefreshToken(user, "family-2", tokenHasher.hash("old"), NOW.plusSeconds(60), null, null);
        rotated.revoke(RevocationReason.ROTATED, NOW.minusSeconds(5));
        when(repository.findByTokenHashForUpdate(tokenHasher.hash("old"))).thenReturn(Optional.of(rotated));

        assertThatThrownBy(() -> sessionService.rotate("old", CLIENT))
                .isInstanceOf(UnauthorizedException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.REFRESH_TOKEN_REUSED);
        verify(repository).revokeFamily("family-2", RevocationReason.REUSE_DETECTED, NOW);
    }

    @Test
    void loggedOutTokenIsInvalidWithoutFamilyRevocation() {
        RefreshToken loggedOut = new RefreshToken(user, "family-3", tokenHasher.hash("gone"), NOW.plusSeconds(60), null, null);
        loggedOut.revoke(RevocationReason.LOGOUT, NOW.minusSeconds(5));
        when(repository.findByTokenHashForUpdate(tokenHasher.hash("gone"))).thenReturn(Optional.of(loggedOut));

        assertThatThrownBy(() -> sessionService.rotate("gone", CLIENT))
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_TOKEN);
        verify(repository, never()).revokeFamily(anyString(), any(), any());
    }

    @Test
    void expiredAndUnknownTokensAreInvalid() {
        RefreshToken expired = new RefreshToken(user, "family-4", tokenHasher.hash("expired"), NOW, null, null);
        when(repository.findByTokenHashForUpdate(tokenHasher.hash("expired"))).thenReturn(Optional.of(expired));
        when(repository.findByTokenHashForUpdate(tokenHasher.hash("unknown"))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> sessionService.rotate("expired", CLIENT)).extracting("errorCode").isEqualTo(ErrorCode.INVALID_TOKEN);
        assertThatThrownBy(() -> sessionService.rotate("unknown", CLIENT)).extracting("errorCode").isEqualTo(ErrorCode.INVALID_TOKEN);
    }

    @Test
    void blockedUserCannotRefresh() {
        user.block("fraud");
        RefreshToken token = new RefreshToken(user, "family-5", tokenHasher.hash("blocked"), NOW.plusSeconds(60), null, null);
        when(repository.findByTokenHashForUpdate(tokenHasher.hash("blocked"))).thenReturn(Optional.of(token));

        assertThatThrownBy(() -> sessionService.rotate("blocked", CLIENT)).extracting("errorCode").isEqualTo(ErrorCode.INVALID_TOKEN);
        verify(repository).revokeFamily(eq("family-5"), eq(RevocationReason.ACCOUNT_BLOCKED), eq(NOW));
    }
}
