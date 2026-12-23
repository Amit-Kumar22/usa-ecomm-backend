package com.biharibazaar.api.segment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

@Schema(name = "SegmentRequest", description = "Every rule is optional; customers must match all given rules. "
        + "Orders and spend count paid orders only")
public record SegmentRequest(
        @Schema(example = "Loyal buyers") @NotBlank @Size(max = 80) String name,
        @Size(max = 500) String description,
        @Schema(example = "3") @Min(0) @Max(100000) Integer minOrders,
        @Min(0) @Max(100000) Integer maxOrders,
        @Schema(example = "100.00") @DecimalMin("0.00") @Digits(integer = 8, fraction = 2) BigDecimal minSpend,
        @DecimalMin("0.00") @Digits(integer = 8, fraction = 2) BigDecimal maxSpend,
        @Schema(description = "Last order at most this many days ago") @Min(1) @Max(3650) Integer orderedWithinDays,
        @Schema(description = "No order for at least this many days (win-back)") @Min(1) @Max(3650) Integer notOrderedForDays,
        @Schema(description = "Signed up within this many days") @Min(1) @Max(3650) Integer joinedWithinDays,
        @Schema(description = "Shipped to any of these states", example = "[\"NJ\", \"NY\"]") @Size(max = 60)
        List<@Pattern(regexp = "[A-Za-z]{2}") String> states,
        @Schema(description = "true: only customers who agreed to marketing email; empty: anyone") Boolean marketingOptIn
) {
}
