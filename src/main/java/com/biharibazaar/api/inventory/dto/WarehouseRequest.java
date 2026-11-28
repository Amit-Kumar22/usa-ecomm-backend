package com.biharibazaar.api.inventory.dto;

import com.biharibazaar.api.common.validation.ValidationPatterns;
import com.biharibazaar.api.inventory.domain.WarehouseType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(name = "WarehouseRequest")
public record WarehouseRequest(
        @Schema(description = "Create only; immutable afterwards", example = "US-NJ-01")
        @Pattern(regexp = "^[A-Z0-9][A-Z0-9-]{2,31}$", message = "must be 3-32 upper-case letters, digits or dashes") String code,
        @Schema(description = "Create only", example = "FULFILMENT_HUB") WarehouseType type,
        @NotBlank @Size(max = 120) String name,
        @Size(max = 120) String addressLine1,
        @Size(max = 120) String addressLine2,
        @Size(max = 64) String city,
        @Size(max = 64) String region,
        @Size(max = 12) String postalCode,
        @Schema(example = "IN") @NotBlank @Pattern(regexp = "^[A-Z]{2}$", message = "must be an ISO-3166 alpha-2 code") String countryCode,
        @Schema(example = "Asia/Kolkata") @NotBlank @Size(max = 40) String timeZone,
        @Size(max = 120) String contactName,
        @Pattern(regexp = ValidationPatterns.E164_PHONE, message = "must be in E.164 format") String contactPhone,
        @Email @Size(max = 254) String contactEmail,
        Boolean active
) {
}
