package com.biharibazaar.api.shipping.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

@Schema(name = "ShippingSlabsRequest", description = "Replaces every slab of one zone and service level. An empty list "
        + "turns the service level off in this zone.")
public record ShippingSlabsRequest(@NotNull @Size(max = 100) @Valid List<@NotNull Slab> slabs) {

    @Schema(name = "ShippingSlab")
    public record Slab(
            @Schema(description = "Highest chargeable weight in grams, inclusive", example = "1000")
            @NotNull @Min(1) @Max(1000000) Integer upToWeightG,
            @Schema(description = "USD", example = "24.50")
            @NotNull @DecimalMin("0.00") @Digits(integer = 6, fraction = 2) BigDecimal price
    ) {
    }
}
