package com.biharibazaar.api.catalog.domain;

/**
 * What kind of goods a product is. It decides which details are required before publishing and how
 * stock is handled (food has expiry dates, clothes do not).
 */
public enum ProductType {
    /** Sweets, snacks, pickles and other food: US food labelling, expiry dates, FDA Prior Notice. */
    FOOD,
    /** Lehenga, chunari, kurta and other clothes: sizes, colours, fabric and care details. */
    APPAREL
}
