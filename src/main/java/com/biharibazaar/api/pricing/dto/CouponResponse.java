package com.biharibazaar.api.pricing.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.pricing.domain.CouponType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Schema(name = "Coupon")
public record CouponResponse(
        String publicId,
        @Schema(example = "WELCOME10") String code,
        String description,
        CouponType type,
        @Schema(example = "10") BigDecimal percentOff,
        MoneyResponse amountOff,
        MoneyResponse minOrderValue,
        MoneyResponse maxDiscount,
        Instant validFrom,
        Instant validTo,
        Integer usageLimitTotal,
        Integer usageLimitPerUser,
        boolean firstOrderOnly,
        List<String> categoryIds,
        List<String> productIds,
        boolean active,
        @Schema(description = "Uses that count towards the limit, including orders awaiting payment", example = "12") long timesUsed,
        Instant createdAt,
        Instant updatedAt
) {
}
