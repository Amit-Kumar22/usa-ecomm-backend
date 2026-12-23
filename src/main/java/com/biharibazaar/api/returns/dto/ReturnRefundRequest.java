package com.biharibazaar.api.returns.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Schema(name = "ReturnRefundRequest")
public record ReturnRefundRequest(
        @Schema(description = "Leave out to refund expectedRefund", example = "20.00") @DecimalMin("0.01")
        @Digits(integer = 8, fraction = 2) BigDecimal amount,
        @Schema(description = "Shown to the customer") @Size(max = 1000) String note
) {
}
