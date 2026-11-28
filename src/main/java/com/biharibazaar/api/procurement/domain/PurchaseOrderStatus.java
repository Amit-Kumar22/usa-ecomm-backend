package com.biharibazaar.api.procurement.domain;

public enum PurchaseOrderStatus {
    /** Being prepared; items can be edited. */
    DRAFT,
    /** Sent to the supplier; awaiting delivery. */
    SENT,
    PARTIALLY_RECEIVED,
    RECEIVED,
    CANCELLED
}
