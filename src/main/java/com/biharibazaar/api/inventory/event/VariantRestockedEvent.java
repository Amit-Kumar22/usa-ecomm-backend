package com.biharibazaar.api.inventory.event;

/**
 * New units of a variant became sellable: a batch passed its quality check, or a count was corrected
 * upwards. Listeners check current availability themselves.
 *
 * @param variantId internal id of the product variant
 */
public record VariantRestockedEvent(Long variantId) {
}
