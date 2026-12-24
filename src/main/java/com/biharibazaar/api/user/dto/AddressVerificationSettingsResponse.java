package com.biharibazaar.api.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

public record AddressVerificationSettingsResponse(
        boolean enabled,
        boolean requireDeliverable,
        @Schema(description = "USPS or Smarty (testing); empty when the server has no credentials", example = "USPS")
        String provider,
        @Schema(description = "The server has credentials for a service") boolean providerConfigured,
        @Schema(description = "e.g. https://apis.usps.com, https://apis-tem.usps.com (USPS test) or Smarty's URL")
        String providerApiUrl,
        @Schema(description = "Addresses are checked right now: enabled and configured") boolean active,
        Instant updatedAt,
        String updatedBy
) {
}
