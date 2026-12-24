package com.biharibazaar.api.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

public record AddressVerificationSettingsResponse(
        boolean enabled,
        boolean requireDeliverable,
        @Schema(description = "USPS_CLIENT_ID and USPS_CLIENT_SECRET are set on the server") boolean uspsConfigured,
        @Schema(description = "apis.usps.com (live) or apis-tem.usps.com (USPS test)") String uspsApiUrl,
        @Schema(description = "Addresses are checked right now: enabled and configured") boolean active,
        Instant updatedAt,
        String updatedBy
) {
}
