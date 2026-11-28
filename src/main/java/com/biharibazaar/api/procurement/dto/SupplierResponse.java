package com.biharibazaar.api.procurement.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.time.LocalDate;

@Schema(name = "Supplier")
public record SupplierResponse(
        String publicId,
        @Schema(example = "SUP-2026-000001") String code,
        String name,
        String contactPerson,
        String phone,
        String email,
        String addressLine1,
        String addressLine2,
        String city,
        String district,
        String state,
        String postalCode,
        String gstin,
        String fssaiLicenseNo,
        LocalDate fssaiValidUntil,
        @Schema(description = "FSSAI licence lapses within 30 days or has lapsed") boolean fssaiExpiringSoon,
        BankDetailsResponse bankDetails,
        Integer rating,
        String notes,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
}
