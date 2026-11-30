package com.biharibazaar.api.payment.domain;

public enum RefundStatus {
    /** Requested; not confirmed yet. It already counts towards the refund limit. */
    PENDING,
    COMPLETED,
    FAILED,
    CANCELLED;

    public boolean countsTowardsLimit() {
        return this == PENDING || this == COMPLETED;
    }
}
