package com.biharibazaar.api.returns.domain;

public enum ReturnStatus {
    REQUESTED, APPROVED, SHIPPED_BACK, RECEIVED, REFUNDED, REJECTED, CANCELLED;

    public boolean isOpen() {
        return this == REQUESTED || this == APPROVED || this == SHIPPED_BACK || this == RECEIVED;
    }
}
