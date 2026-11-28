package com.biharibazaar.api.auth.service;

import com.biharibazaar.api.auth.config.AuthProperties;
import com.biharibazaar.api.auth.domain.PasswordResetToken;
import com.biharibazaar.api.auth.repository.PasswordResetTokenRepository;
import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ApiException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.security.TokenHasher;
import com.biharibazaar.api.user.domain.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Single-use password links: resets (30 minutes by default) and staff invitations (72 hours). Issuing
 * a new link invalidates the user's earlier unused links.
 */
@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY, noRollbackFor = ApiException.class)
public class PasswordResetService {

    private final PasswordResetTokenRepository tokenRepository;
    private final TokenHasher tokenHasher;
    private final AuthProperties authProperties;
    private final Clock clock;

    public IssuedLink issue(User user, PasswordResetToken.Purpose purpose, String requestedIp) {
        Instant now = Instant.now(clock);
        tokenRepository.findByUserAndUsedAtIsNull(user).forEach(previous -> previous.markUsed(now));
        Duration validity = purpose == PasswordResetToken.Purpose.INVITE
                ? authProperties.staffInviteTtl()
                : authProperties.passwordResetTtl();
        String rawToken = tokenHasher.newOpaqueToken();
        tokenRepository.save(new PasswordResetToken(user, purpose, tokenHasher.hash(rawToken), now.plus(validity),
                requestedIp));
        return new IssuedLink(rawToken, validity);
    }

    /**
     * Marks the token used and returns its user.
     */
    public User consume(String rawToken) {
        Instant now = Instant.now(clock);
        PasswordResetToken token = tokenRepository.findByTokenHashForUpdate(tokenHasher.hash(rawToken))
                .filter(candidate -> candidate.isUsable(now))
                .orElseThrow(() -> new BusinessRuleException(ErrorCode.INVALID_RESET_TOKEN,
                        "This link is invalid or has expired. Request a new one."));
        token.markUsed(now);
        return token.getUser();
    }

    public record IssuedLink(String token, Duration validity) {

        @Override
        public String toString() {
            return "IssuedLink[validity=" + validity + "]";
        }
    }
}
