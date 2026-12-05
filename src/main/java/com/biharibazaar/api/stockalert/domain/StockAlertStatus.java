package com.biharibazaar.api.stockalert.domain;

public enum StockAlertStatus {
    /** Waiting for stock. */
    ACTIVE,
    /** The customer was told; subscribing again makes it ACTIVE. */
    NOTIFIED,
    CANCELLED
}
