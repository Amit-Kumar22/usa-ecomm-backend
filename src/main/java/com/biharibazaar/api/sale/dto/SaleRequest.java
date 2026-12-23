package com.biharibazaar.api.sale.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Schema(name = "SaleRequest", description = "Give productIds, categoryIds or both; categories are expanded to their "
        + "products when saved")
public record SaleRequest(
        @Schema(example = "Chhath Flash Sale") @NotBlank @Size(max = 120) String name,
        @Schema(description = "Optional; made from the name when empty", example = "chhath-flash-sale")
        @Size(max = 140) @Pattern(regexp = "^[a-z0-9]+(-[a-z0-9]+)*$") String slug,
        @Size(max = 500) String description,
        @Size(max = 500) String bannerUrl,
        @Schema(example = "15") @NotNull @DecimalMin(value = "1") @DecimalMax("90") @Digits(integer = 2, fraction = 2)
        BigDecimal percentOff,
        @NotNull Instant startsAt,
        @NotNull Instant endsAt,
        @Schema(description = "Product public ids") @Size(max = 500) List<@NotBlank String> productIds,
        @Schema(description = "Category public ids; their active products are added") @Size(max = 20)
        List<@NotBlank String> categoryIds
) {
}
