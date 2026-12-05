package com.biharibazaar.api.notification.domain;

/**
 * Decides which preferences apply. TRANSACTIONAL email is always sent; MARKETING needs consent and carries an
 * unsubscribe link; STAFF goes to operators.
 */
public enum NotificationCategory {
    TRANSACTIONAL,
    MARKETING,
    STAFF
}
