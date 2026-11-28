package com.biharibazaar.api.inventory.domain;

public enum ReservationStatus {
    /** Held at checkout; released automatically when it expires. */
    ACTIVE,
    /** Payment succeeded; held until shipped, no expiry. */
    CONFIRMED,
    RELEASED,
    EXPIRED,
    /** Shipped; stock has left the warehouse. */
    CONSUMED;

    public boolean isOpen() {
        return this == ACTIVE || this == CONFIRMED;
    }
}
