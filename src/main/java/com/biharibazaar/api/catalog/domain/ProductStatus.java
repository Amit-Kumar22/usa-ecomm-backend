package com.biharibazaar.api.catalog.domain;

public enum ProductStatus {
    /** Being prepared; not visible on the storefront. */
    DRAFT,
    /** Published; visible and purchasable. */
    ACTIVE,
    /** Withdrawn from sale; kept for order history. */
    ARCHIVED
}
