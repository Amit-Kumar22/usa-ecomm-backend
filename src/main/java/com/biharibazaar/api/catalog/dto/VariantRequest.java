package com.biharibazaar.api.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Schema(name = "VariantRequest", description = "Prices are decimal strings: price/compareAtPrice in USD, costPrice in INR")
public record VariantRequest(
        @Schema(example = "THK-500G") @NotBlank
        @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9-]{2,39}$", message = "must be 3-40 letters, digits or dashes")
        String sku,
        @Schema(description = "Required for food. For clothing it defaults to the size and colour", example = "500 g")
        @Size(max = 80) String name,
        @Schema(example = "500") @NotNull @Positive @Max(100000) Integer netWeightG,
        @Schema(description = "Packed weight used for courier rates", example = "560") @NotNull @Positive @Max(100000)
        Integer shippingWeightG,
        @Schema(example = "220") @Positive @Max(2000) Integer lengthMm,
        @Schema(example = "150") @Positive @Max(2000) Integer widthMm,
        @Schema(example = "80") @Positive @Max(2000) Integer heightMm,
        @Schema(example = "12.99") @NotNull @DecimalMin(value = "0.01") @Digits(integer = 6, fraction = 2) BigDecimal price,
        @Schema(example = "15.99") @DecimalMin(value = "0.01") @Digits(integer = 6, fraction = 2) BigDecimal compareAtPrice,
        @Schema(description = "INR purchase cost, never shown publicly", example = "180.00")
        @DecimalMin(value = "0.00") @Digits(integer = 8, fraction = 2) BigDecimal costPrice,
        @Schema(example = "8901234567890") @Pattern(regexp = "^[0-9A-Za-z-]{6,32}$", message = "must be 6-32 letters, digits or dashes")
        String barcode,
        @Schema(example = "10") @Min(1) @Max(99) Integer maxQtyPerOrder,
        @Schema(example = "0") Integer sortOrder,
        @Schema(example = "true") Boolean active,
        @Schema(description = "Clothing only, and required there. On update, omit to keep the current size", example = "M")
        @Size(max = 20)
        @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9 ./-]{0,19}$", message = "must be 1-20 letters, digits, spaces or . / -")
        String size,
        @Schema(description = "Clothing only. On update, omit to keep the current value or send \"\" to clear it",
                example = "Maroon") @Size(max = 40) String colour,
        @Schema(description = "Clothing only; swatch colour. On update, omit to keep or send \"\" to clear",
                example = "#8B1A2B")
        @Pattern(regexp = "^(#[0-9A-Fa-f]{6})?$", message = "must be a colour like #8B1A2B") String colourHex
) {
}
