package com.biharibazaar.api.shipping.domain;

public enum ShipmentKind {
    ORIGINAL,
    /** Replaces damaged, wrong or missing items. Never changes the order's status. */
    RESHIP
}
