package com.biharibazaar.api.combo.dto;

import com.biharibazaar.api.pricing.domain.CouponType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Schema(name = "ComboRequest", description = "A buy-together deal. Each complete set in a cart gets the discount")
public record ComboRequest(
        @Schema(example = "Chhath Puja Combo") @NotBlank @Size(max = 160) String name,
        @Schema(description = "Optional; made from the name when blank", example = "chhath-puja-combo")
        @Size(max = 80) @Pattern(regexp = "^$|^[a-z0-9]+(-[a-z0-9]+)*$", message = "must be lower-case words joined by dashes")
        String slug,
        @Schema(example = "Thekua, Khaja and Anarsa: everything for the puja thali") @Size(max = 1000) String description,
        @Schema(description = "Picture for the combo card, e.g. a media library URL") @Size(max = 500) String imageUrl,
        @Schema(example = "PERCENTAGE") @NotNull CouponType discountType,
        @Schema(description = "PERCENTAGE only: percent off the set's selling price", example = "15")
        @DecimalMin(value = "0.01") @DecimalMax(value = "99.99") @Digits(integer = 2, fraction = 2) BigDecimal percentOff,
        @Schema(description = "FLAT only: USD off each complete set", example = "5.00")
        @DecimalMin(value = "0.01") @Digits(integer = 6, fraction = 2) BigDecimal amountOff,
        @Schema(description = "Optional start") Instant validFrom,
        @Schema(description = "Optional end (exclusive)") Instant validTo,
        @Schema(example = "true") @NotNull Boolean active,
        @Schema(description = "Lower shows first", example = "0") @Min(0) @Max(10000) Integer sortOrder,
        @Schema(description = "1-10 different variants; one set needs at least 2 units in all")
        @NotNull @Size(min = 1, max = 10) List<@Valid @NotNull Item> items
) {

    @Schema(name = "ComboItemRequest")
    public record Item(
            @Schema(description = "Variant publicId") @NotBlank @Size(max = 36) String variantId,
            @Schema(description = "Units of this variant in one set", example = "1") @NotNull @Min(1) @Max(20) Integer quantity
    ) {
    }
}
