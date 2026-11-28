package com.biharibazaar.api.user.domain;

/**
 * Published (synchronously, inside the transaction) when a user's existing sessions must end. The
 * auth module listens and revokes refresh tokens so the change takes effect at the next refresh.
 */
public record UserAccessRevokedEvent(User user, Cause cause) {

    public enum Cause {
        BLOCKED,
        DELETED,
        ROLES_CHANGED
    }
}
