package com.biharibazaar.api.review.domain;

public enum ReviewStatus {
    /** Waiting for moderation; only its author sees it. */
    PENDING,
    /** Public and counted in the product's rating. */
    APPROVED,
    /** Not published; the author sees the reason and may edit it. */
    REJECTED
}
