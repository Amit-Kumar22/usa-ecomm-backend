package com.biharibazaar.api.user.domain;

/**
 * Result of the USPS check of an address.
 */
public enum AddressCheckStatus {
    /** USPS knows this delivery point. */
    VERIFIED,
    /** The building exists but needs an apartment or suite number. */
    NEEDS_UNIT,
    /** The building exists but USPS does not know the apartment or suite number. */
    BAD_UNIT,
    /** USPS could not find the address. */
    NOT_FOUND,
    /** USPS could not be asked (down, slow or over quota). */
    UNAVAILABLE,
    /** The check is off. */
    NOT_CHECKED;

    public boolean undeliverable() {
        return this == NEEDS_UNIT || this == BAD_UNIT || this == NOT_FOUND;
    }
}
