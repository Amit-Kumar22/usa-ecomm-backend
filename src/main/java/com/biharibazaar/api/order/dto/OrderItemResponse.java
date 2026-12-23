package com.biharibazaar.api.order.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@Schema(name = "OrderItem")
public record OrderItemResponse(
        String variantId,
        String productId,
        @Schema(example = "THK-500G") String sku,
        @Schema(example = "Gaya Thekua") String productName,
        @Schema(example = "500 g") String variantName,
        @Schema(example = "190590") String hsCode,
        @Schema(example = "2") int quantity,
        MoneyResponse regularUnitPrice,
        MoneyResponse unitPrice,
        @Schema(description = "This line's share of combo savings") MoneyResponse comboDiscount,
        MoneyResponse couponDiscount,
        @Schema(description = "Line value after all discounts") MoneyResponse netAmount,
        @Schema(example = "12.5") BigDecimal dutyRatePercent,
        MoneyResponse importDuty
) {
}
