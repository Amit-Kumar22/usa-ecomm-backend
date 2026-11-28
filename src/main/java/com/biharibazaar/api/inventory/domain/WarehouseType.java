package com.biharibazaar.api.inventory.domain;

public enum WarehouseType {
    /** Stock bought in India and shipped internationally to customers (the Bihar warehouse). */
    ORIGIN,
    /** A destination-country hub shipping domestically (e.g. a future US fulfilment centre). */
    FULFILMENT_HUB
}
