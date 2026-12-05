package com.biharibazaar.api.notification.domain;

public enum NotificationStatus {
    /** Waiting for its first or next attempt. */
    PENDING,
    /** Claimed by a sender; tried again if the claim expires. */
    SENDING,
    SENT,
    /** Gave up: a permanent error, or too many attempts. An admin can retry it. */
    FAILED,
    /** Nothing to deliver to, e.g. no registered device. */
    SKIPPED
}
