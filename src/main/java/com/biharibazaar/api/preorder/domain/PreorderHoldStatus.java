package com.biharibazaar.api.preorder.domain;

public enum PreorderHoldStatus {
    /** Order placed, not paid yet. */
    ACTIVE,
    /** Paid; waiting for stock. */
    CONFIRMED,
    /** Stock arrived and is held for the order like any other line. */
    ALLOCATED,
    RELEASED
}
