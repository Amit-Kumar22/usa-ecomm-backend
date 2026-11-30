package com.biharibazaar.api.pricing.dto;

import com.biharibazaar.api.pricing.domain.CouponType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;

@Schema(name = "CouponRequest", description = "Amounts are in USD. A PERCENTAGE coupon needs percentOff, and a FLAT coupon "
        + "needs amountOff. Without categories and products it applies to the whole cart.")
public record CouponRequest(
        @Schema(description = "Not case-sensitive. Cannot be changed after creation", example = "WELCOME10")
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9_-]{2,31}$", message = "must be 3-32 letters, digits, dashes or underscores")
        String code,
        @Schema(example = "10% off your first order") @Size(max = 255) String description,
        @Schema(example = "PERCENTAGE") @NotNull CouponType type,
        @Schema(example = "10") @DecimalMin("0.01") @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal percentOff,
        @Schema(description = "FLAT only") @DecimalMin("0.01") @Digits(integer = 6, fraction = 2) BigDecimal amountOff,
        @Schema(description = "Goods at selling prices, before the coupon. Default 0", example = "30.00")
        @DecimalMin("0.00") @Digits(integer = 8, fraction = 2) BigDecimal minOrderValue,
        @Schema(example = "15.00") @DecimalMin("0.01") @Digits(integer = 6, fraction = 2) BigDecimal maxDiscount,
        @Schema(description = "Start, inclusive (UTC). Empty = now", example = "2026-12-01T00:00:00Z") Instant validFrom,
        @Schema(description = "End, exclusive (UTC). Empty = never ends", example = "2027-01-01T00:00:00Z") Instant validTo,
        @Schema(description = "Empty = unlimited", example = "500") @Positive Integer usageLimitTotal,
        @Schema(description = "Empty = unlimited", example = "1") @Positive Integer usageLimitPerUser,
        @Schema(description = "Default false", example = "true") Boolean firstOrderOnly,
        @Schema(description = "Category publicIds; sub-categories are included", example = "[]")
        @Size(max = 100) Set<@NotBlank String> categoryIds,
        @Schema(description = "Product publicIds", example = "[]") @Size(max = 500) Set<@NotBlank String> productIds,
        @Schema(description = "Default true", example = "true") Boolean active
) {
}
