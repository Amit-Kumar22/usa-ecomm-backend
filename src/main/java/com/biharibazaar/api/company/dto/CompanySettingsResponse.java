package com.biharibazaar.api.company.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(name = "CompanySettings")
public record CompanySettingsResponse(
        @Schema(description = "False until an admin saves the settings; no documents can be made until then")
        boolean configured,
        @Schema(description = "Fields still needed for customs documents", example = "[\"iec\"]") List<String> missingForExport,
        String legalName, String addressLine1, String addressLine2, String city, String state, String postalCode,
        String countryCode, String phone, String email, String iec, String gstin, String fssaiLicenseNo,
        String fdaRegistrationNo, Instant updatedAt
) {
}
