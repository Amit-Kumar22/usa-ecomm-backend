package com.biharibazaar.api.company.dto;

import com.biharibazaar.api.common.validation.ValidationPatterns;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(name = "CompanySettingsRequest", description = "Printed on invoices. Customs documents also need iec, gstin, "
        + "fssaiLicenseNo and fdaRegistrationNo. Copy them from the official certificates.")
public record CompanySettingsRequest(
        @NotBlank @Size(max = 160) String legalName,
        @NotBlank @Size(max = 120) String addressLine1,
        @Size(max = 120) String addressLine2,
        @Schema(example = "Patna") @NotBlank @Size(max = 64) String city,
        @Schema(example = "Bihar") @NotBlank @Size(max = 64) String state,
        @Schema(example = "800001") @NotBlank @Size(max = 12) String postalCode,
        @Schema(example = "IN") @NotBlank @Pattern(regexp = "^[A-Z]{2}$", message = "must be a two-letter country code")
        String countryCode,
        @Schema(example = "+916122345678") @NotBlank
        @Pattern(regexp = ValidationPatterns.E164_PHONE, message = "must be in E.164 format") String phone,
        @NotBlank @Email @Size(max = 254) String email,
        @Schema(description = "Importer Exporter Code: 10 capital letters or digits")
        @Pattern(regexp = "^$|^[A-Z0-9]{10}$", message = "must be 10 capital letters or digits") String iec,
        @Schema(description = "15 characters")
        @Pattern(regexp = "^$|^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$", message = "must be a valid GSTIN")
        String gstin,
        @Schema(description = "14 digits")
        @Pattern(regexp = "^$|^[0-9]{14}$", message = "must have 14 digits") String fssaiLicenseNo,
        @Schema(description = "US FDA food facility registration number, 11 digits")
        @Pattern(regexp = "^$|^[0-9]{11}$", message = "must have 11 digits") String fdaRegistrationNo
) {
}
