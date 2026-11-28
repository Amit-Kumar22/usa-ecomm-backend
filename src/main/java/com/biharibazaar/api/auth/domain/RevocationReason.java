package com.biharibazaar.api.auth.domain;

public enum RevocationReason {
    /** Exchanged for a new token; presenting it again signals theft. */
    ROTATED,
    LOGOUT,
    LOGOUT_ALL,
    REUSE_DETECTED,
    PASSWORD_CHANGED,
    ACCOUNT_BLOCKED,
    ACCOUNT_DELETED,
    ROLES_CHANGED
}
