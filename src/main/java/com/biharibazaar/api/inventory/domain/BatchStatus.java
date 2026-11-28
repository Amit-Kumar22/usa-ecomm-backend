package com.biharibazaar.api.inventory.domain;

public enum BatchStatus {
    ACTIVE,
    /** Past its expiry date; marked by the daily expiry job and never sellable again. */
    EXPIRED
}
