package com.biharibazaar.api.auth.service;

import com.biharibazaar.api.auth.domain.RevocationReason;
import com.biharibazaar.api.auth.repository.OtpCodeRepository;
import com.biharibazaar.api.auth.repository.PasswordResetTokenRepository;
import com.biharibazaar.api.user.domain.UserAccessRevokedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Ends sessions when the user module blocks, deletes or re-roles an account. Runs synchronously in the
 * publisher's transaction, so the revocation commits or rolls back together with the account change.
 * Access tokens already issued stay valid until they expire (at most the access-token TTL).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SessionRevocationListener {

    private final SessionService sessionService;
    private final OtpCodeRepository otpCodeRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;

    @EventListener
    public void onAccessRevoked(UserAccessRevokedEvent event) {
        RevocationReason reason = switch (event.cause()) {
            case BLOCKED -> RevocationReason.ACCOUNT_BLOCKED;
            case DELETED -> RevocationReason.ACCOUNT_DELETED;
            case ROLES_CHANGED -> RevocationReason.ROLES_CHANGED;
        };
        int revoked = sessionService.revokeAll(event.user(), reason);
        if (event.cause() == UserAccessRevokedEvent.Cause.DELETED) {
            otpCodeRepository.deleteAllForUser(event.user());
            passwordResetTokenRepository.deleteAllForUser(event.user());
        }
        log.info("Revoked {} session(s) of user {} ({})", revoked, event.user().getPublicId(), event.cause());
    }
}
