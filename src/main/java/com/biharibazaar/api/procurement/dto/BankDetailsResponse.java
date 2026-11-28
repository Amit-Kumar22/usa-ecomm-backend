package com.biharibazaar.api.procurement.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "BankDetails")
public record BankDetailsResponse(
        String accountHolderName,
        String bankName,
        @Schema(description = "Masked except on the dedicated SUPER_ADMIN endpoint", example = "*******6789") String accountNumber,
        String ifsc,
        String branch
) {
}
