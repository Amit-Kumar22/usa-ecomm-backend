package com.biharibazaar.api.issue.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Schema(name = "IssueRefundRequest")
public record IssueRefundRequest(
        @Schema(description = "In the order's currency, up to what can still be refunded", example = "10.00")
        @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal amount,
        @Schema(description = "Shown to the customer", example = "Sorry about this. We have refunded the damaged pack.")
        @NotBlank @Size(max = 1000) String note
) {
}
