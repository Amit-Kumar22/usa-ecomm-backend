package com.biharibazaar.api.returns.dto;

import com.biharibazaar.api.returns.domain.RefundMethod;
import com.biharibazaar.api.returns.domain.ReturnReason;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

@Schema(name = "CreateReturnRequest")
public record CreateReturnRequest(
        @NotBlank @Size(max = 36) String orderId,
        @NotEmpty @Size(max = 50) List<@Valid @NotNull Line> items,
        @NotNull ReturnReason reason,
        @Size(max = 1000) String comment,
        @Schema(description = "ORIGINAL (PayPal, default) or STORE_CREDIT when allowed") RefundMethod refundMethod
) {

    public record Line(@Schema(description = "itemId from the order") @NotBlank @Size(max = 36) String itemId,
                       @NotNull @Min(1) @Max(99) Integer quantity) {
    }
}
