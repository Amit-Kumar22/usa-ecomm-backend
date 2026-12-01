package com.biharibazaar.api.shipping.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(name = "BookShipmentRequest")
public record BookShipmentRequest(
        @Schema(description = "Only MANUAL for now", example = "MANUAL") @NotBlank @Size(max = 32) String provider,
        @Schema(description = "Required for MANUAL", example = "DHL Express") @Size(max = 64) String carrier,
        @Schema(description = "Air waybill number. Required for MANUAL", example = "1234567890")
        @Pattern(regexp = "^[A-Za-z0-9 -]{4,64}$", message = "must be 4-64 letters, digits, spaces or dashes")
        String trackingNumber,
        @Schema(description = "The courier's tracking page for this parcel; must be https", example = "https://example.com/track/1234567890")
        @Pattern(regexp = "^https://[^\\s\"<>]{4,500}$", message = "must be an https URL") String trackingUrl
) {
}
