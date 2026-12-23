package com.biharibazaar.api.combo.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.pricing.domain.CouponType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Schema(name = "Combo", description = "A buy-together deal with today's prices")
public record ComboResponse(
        String comboId,
        @Schema(example = "chhath-puja-combo") String slug,
        @Schema(example = "Chhath Puja Combo") String name,
        String description,
        String imageUrl,
        @Schema(example = "PERCENTAGE") CouponType discountType,
        @Schema(example = "15") BigDecimal percentOff,
        MoneyResponse amountOff,
        List<Item> items,
        @Schema(description = "One set at regular (compare-at) prices") MoneyResponse regularPrice,
        @Schema(description = "One set at today's selling prices, before the combo discount") MoneyResponse setPrice,
        @Schema(description = "What one set costs with the combo discount") MoneyResponse comboPrice,
        @Schema(description = "setPrice - comboPrice") MoneyResponse saving,
        @Schema(description = "Every item can be bought now in the set quantity") boolean available,
        Instant validFrom,
        Instant validTo,
        boolean active,
        int sortOrder
) {

    @Schema(name = "ComboItem")
    public record Item(String variantId, String productId, String productSlug, String productName, String variantName,
                       String imageUrl, @Schema(example = "1") int quantity, MoneyResponse unitPrice,
                       MoneyResponse regularUnitPrice, boolean available) {
    }
}
