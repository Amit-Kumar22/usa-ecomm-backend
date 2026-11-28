package com.biharibazaar.api.procurement.dto;

import com.biharibazaar.api.common.validation.ValidationPatterns;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

@Schema(name = "SupplierRequest")
public record SupplierRequest(
        @Schema(example = "Gaya Didi Kitchen SHG") @NotBlank @Size(max = 160) String name,
        @Schema(example = "Sunita Devi") @Size(max = 120) String contactPerson,
        @Schema(example = "+919876543210") @Pattern(regexp = ValidationPatterns.E164_PHONE, message = "must be in E.164 format") String phone,
        @Email @Size(max = 254) String email,
        @Size(max = 120) String addressLine1,
        @Size(max = 120) String addressLine2,
        @Schema(example = "Gaya") @Size(max = 64) String city,
        @Schema(example = "Gaya") @Size(max = 64) String district,
        @Schema(example = "Bihar") @Size(max = 64) String state,
        @Schema(example = "823001") @Pattern(regexp = "^[1-9][0-9]{5}$", message = "must be a 6-digit PIN code") String postalCode,
        @Schema(description = "Optional for small producers", example = "10ABCDE1234F1Z5")
        @Pattern(regexp = "^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$", message = "must be a valid GSTIN") String gstin,
        @Schema(example = "10423010000123") @Pattern(regexp = "^[0-9]{14}$", message = "must be the 14-digit FSSAI licence number") String fssaiLicenseNo,
        LocalDate fssaiValidUntil,
        @Valid BankDetailsRequest bankDetails,
        @Min(1) @Max(5) Integer rating,
        @Size(max = 1000) String notes,
        Boolean active
) {
}
