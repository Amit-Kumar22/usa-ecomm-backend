package com.biharibazaar.api.pricing.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "CustomsFee")
public record CustomsFeeResponse(
        @Schema(description = "False until an admin sets the fee; checkout is blocked until then") boolean configured,
        MoneyResponse fee
) {
}
