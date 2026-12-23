package com.biharibazaar.api.combo.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * One variant of a combo and how many of it one complete set needs.
 */
@Embeddable
public record ComboItem(
        @Column(name = "variant_id", nullable = false) Long variantId,
        @Column(name = "quantity", nullable = false) int quantity
) {
}
