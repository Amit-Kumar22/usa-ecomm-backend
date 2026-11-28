package com.biharibazaar.api.procurement.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(name = "BankDetailsRequest", description = "Stored encrypted (AES-256-GCM)")
public record BankDetailsRequest(
        @Schema(example = "Sunita Devi") @NotBlank @Size(max = 120) String accountHolderName,
        @Schema(example = "State Bank of India") @NotBlank @Size(max = 120) String bankName,
        @Schema(example = "30123456789") @NotBlank @Pattern(regexp = "^[0-9]{9,18}$", message = "must be 9-18 digits") String accountNumber,
        @Schema(example = "SBIN0001234") @NotBlank @Pattern(regexp = "^[A-Z]{4}0[A-Z0-9]{6}$", message = "must be a valid IFSC") String ifsc,
        @Schema(example = "Gaya Main") @Size(max = 120) String branch
) {

    @Override
    public String toString() {
        return "BankDetailsRequest[ifsc=" + ifsc + "]";
    }
}
