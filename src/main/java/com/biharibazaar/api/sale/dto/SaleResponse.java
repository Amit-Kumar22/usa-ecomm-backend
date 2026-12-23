package com.biharibazaar.api.sale.dto;

import com.biharibazaar.api.sale.domain.SaleStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Schema(name = "Sale")
public record SaleResponse(
        String saleId,
        String slug,
        String name,
        String description,
        String bannerUrl,
        BigDecimal percentOff,
        Instant startsAt,
        Instant endsAt,
        SaleStatus status,
        @Schema(description = "Admin only; null on the storefront") Instant startedAt,
        @Schema(description = "Admin only; null on the storefront") Instant endedAt,
        @Schema(description = "Variants whose price this sale lowered; admin only") Integer discountedVariants,
        List<SaleProduct> products
) {

    @Schema(name = "SaleProduct")
    public record SaleProduct(String productId, String slug, String name) {
    }
}
