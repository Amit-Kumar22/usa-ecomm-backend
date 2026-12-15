package com.biharibazaar.api.catalog.service;

import com.biharibazaar.api.common.money.Money;

import java.util.Set;

/**
 * Current catalog facts about one variant, as needed by carts, pricing, shipping and orders.
 *
 * @param categoryIds the product's category and all its ancestors
 * @param purchasable false when the variant, product or any of its categories is hidden or deleted
 */
/**
 * @param material fibre content of clothing, for customs; {@code null} for food
 * @param apparel  whether the product is clothing
 */
public record StorefrontVariant(Long id, String publicId, String sku, String variantName, Long productId,
                                String productPublicId, String productSlug, String productName, String imageUrl,
                                Money price, Money compareAtPrice, int netWeightG, int shippingWeightG, Integer lengthMm,
                                Integer widthMm, Integer heightMm, String hsCode, String countryOfOrigin,
                                int maxQtyPerOrder, Set<Long> categoryIds, boolean purchasable, String material,
                                boolean apparel) {

    /**
     * The price before the product-level discount: compare-at price when higher, otherwise the price.
     */
    public Money regularPrice() {
        return compareAtPrice != null && compareAtPrice.isGreaterThan(price) ? compareAtPrice : price;
    }
}
