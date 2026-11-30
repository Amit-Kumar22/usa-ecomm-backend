package com.biharibazaar.api.auth.service;

import com.biharibazaar.api.auth.config.AuthProperties;
import com.biharibazaar.api.auth.domain.RefreshToken;
import com.biharibazaar.api.auth.domain.RevocationReason;
import com.biharibazaar.api.auth.dto.AuthTokensResponse;
import com.biharibazaar.api.auth.repository.RefreshTokenRepository;
import com.biharibazaar.api.common.error.ApiException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.UnauthorizedException;
import com.biharibazaar.api.common.web.ClientInfo;
import com.biharibazaar.api.security.TokenHasher;
import com.biharibazaar.api.security.jwt.AccessTokenIssuer;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.domain.UserSignedInEvent;
import com.biharibazaar.api.user.domain.UserStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Sessions = an access token plus a rotating refresh-token family.
 *
 * <p>Rotation: every refresh revokes the presented token (reason {@code ROTATED}) and issues a successor
 * in the same family. Reuse detection: presenting a token that was already rotated means two parties
 * hold the chain (e.g. a stolen token), so the whole family is revoked and both must sign in again.
 * Must run inside the caller's transaction. Exceptions from here do not mark that transaction
 * rollback-only, so a caller declaring {@code noRollbackFor} keeps the revocation.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY, noRollbackFor = ApiException.class)
public class SessionService {

    private static final String TOKEN_TYPE = "Bearer";

    private final RefreshTokenRepository refreshTokenRepository;
    private final AccessTokenIssuer accessTokenIssuer;
    private final TokenHasher tokenHasher;
    private final AuthProperties authProperties;
    private final Clock clock;
    private final ApplicationEventPublisher eventPublisher;

    public AuthTokensResponse start(User user, ClientInfo client) {
        if (client != null && client.guestCartToken() != null) {
            eventPublisher.publishEvent(new UserSignedInEvent(user.getPublicId(), client.guestCartToken()));
        }
        return issue(user, UUID.randomUUID().toString(), client).response();
    }

    public AuthTokensResponse rotate(String rawRefreshToken, ClientInfo client) {
        Instant now = Instant.now(clock);
        RefreshToken current = refreshTokenRepository.findByTokenHashForUpdate(tokenHasher.hash(rawRefreshToken))
                .orElseThrow(SessionService::invalidToken);
        if (current.isRevoked()) {
            if (current.getRevokedReason() == RevocationReason.ROTATED
                    || current.getRevokedReason() == RevocationReason.REUSE_DETECTED) {
                int revoked = refreshTokenRepository.revokeFamily(current.getFamilyId(), RevocationReason.REUSE_DETECTED, now);
                log.warn("Refresh token reuse detected for user {}; revoked {} token(s) in family {}",
                        current.getUser().getPublicId(), revoked, current.getFamilyId());
                throw new UnauthorizedException(ErrorCode.REFRESH_TOKEN_REUSED,
                        "This refresh token was already used. All sessions from this sign-in were ended; sign in again.");
            }
            throw invalidToken();
        }
        if (current.isExpired(now)) {
            throw invalidToken();
        }
        User user = current.getUser();
        if (user.getStatus() != UserStatus.ACTIVE) {
            refreshTokenRepository.revokeFamily(current.getFamilyId(),
                    user.getStatus() == UserStatus.BLOCKED ? RevocationReason.ACCOUNT_BLOCKED : RevocationReason.ACCOUNT_DELETED,
                    now);
            throw invalidToken();
        }
        Issued successor = issue(user, current.getFamilyId(), client);
        current.rotateTo(successor.token(), now);
        return successor.response();
    }

    /**
     * Ends one session. Unknown or already revoked tokens are ignored so logout is idempotent.
     */
    public void revoke(String rawRefreshToken) {
        refreshTokenRepository.findByTokenHash(tokenHasher.hash(rawRefreshToken))
                .ifPresent(token -> token.revoke(RevocationReason.LOGOUT, Instant.now(clock)));
    }

    public int revokeAll(User user, RevocationReason reason) {
        return refreshTokenRepository.revokeAllForUser(user, reason, Instant.now(clock));
    }

    private Issued issue(User user, String familyId, ClientInfo client) {
        Instant now = Instant.now(clock);
        Duration refreshTtl = authProperties.refreshTokenTtl();
        String rawRefresh = tokenHasher.newOpaqueToken();
        RefreshToken refreshToken = refreshTokenRepository.save(new RefreshToken(user, familyId,
                tokenHasher.hash(rawRefresh), now.plus(refreshTtl),
                client == null ? null : client.ipAddress(), client == null ? null : client.userAgent()));
        AccessTokenIssuer.IssuedAccessToken access = accessTokenIssuer.issue(user.getPublicId(), user.getRoles());
        AuthTokensResponse response = new AuthTokensResponse(TOKEN_TYPE, access.value(), access.expiresAt(),
                authProperties.jwt().accessTokenTtl().toSeconds(), rawRefresh, refreshToken.getExpiresAt());
        return new Issued(refreshToken, response);
    }

    private static UnauthorizedException invalidToken() {
        return new UnauthorizedException(ErrorCode.INVALID_TOKEN, "The refresh token is invalid or has expired.");
    }

    private record Issued(RefreshToken token, AuthTokensResponse response) {
    }
}
