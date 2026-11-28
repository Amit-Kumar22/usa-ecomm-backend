package com.biharibazaar.api.user.domain;

public enum UserStatus {
    /** Registered with email + password; must confirm the email OTP before signing in. */
    PENDING_VERIFICATION,
    ACTIVE,
    /** Blocked by staff; cannot sign in or refresh sessions. */
    BLOCKED,
    /** Account deleted at the user's request; personal data anonymised, row kept for order history. */
    DELETED
}
