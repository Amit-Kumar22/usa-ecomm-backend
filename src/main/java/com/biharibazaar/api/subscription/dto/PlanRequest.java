package com.biharibazaar.api.subscription.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

@Schema(name = "SubscriptionPlanRequest")
public record PlanRequest(
        @Schema(example = "Monthly Bihari snacks box") @NotBlank @Size(max = 120) String name,
        @Size(max = 2000) String description,
        @Size(max = 500) String imageUrl,
        @Schema(description = "Days between boxes", example = "30") @NotNull @Min(7) @Max(365) Integer intervalDays,
        @Schema(description = "Off the box's items", example = "10") @NotNull @DecimalMin("0") @DecimalMax("90")
        @Digits(integer = 2, fraction = 2) BigDecimal discountPercent,
        @Schema(description = "Shown and open to new subscribers") @NotNull Boolean active,
        @NotEmpty @Size(max = 30) List<@Valid @NotNull Item> items
) {

    public record Item(@Schema(description = "Variant publicId") @NotBlank @Size(max = 36) String variantId,
                       @NotNull @Min(1) @Max(99) Integer quantity) {
    }
}
