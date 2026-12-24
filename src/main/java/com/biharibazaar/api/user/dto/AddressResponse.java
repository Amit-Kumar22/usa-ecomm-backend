package com.biharibazaar.api.user.dto;

import com.biharibazaar.api.user.domain.AddressType;
import io.swagger.v3.oas.annotations.media.Schema;

import com.biharibazaar.api.user.domain.AddressCheckStatus;
import java.time.Instant;

@Schema(name = "Address")
public record AddressResponse(
        @Schema(example = "0b6f6c1e-2a8d-4f0a-9c4e-5f1f7a2b3c4d") String publicId,
        @Schema(example = "HOME") AddressType addressType,
        @Schema(example = "Asha Kumari") String fullName,
        @Schema(example = "+14155550123") String phone,
        @Schema(example = "1600 Amphitheatre Pkwy") String line1,
        @Schema(example = "Apt 4B") String line2,
        @Schema(example = "Mountain View") String city,
        @Schema(example = "CA") String state,
        @Schema(example = "94043") String zip,
        @Schema(example = "US") String country,
        @Schema(example = "true") boolean defaultAddress,
        @Schema(description = "USPS check: VERIFIED, NEEDS_UNIT, BAD_UNIT, NOT_FOUND, UNAVAILABLE or NOT_CHECKED")
        AddressCheckStatus verificationStatus,
        @Schema(description = "When USPS last checked it") Instant verificationCheckedAt,
        @Schema(description = "Notes from the check, e.g. Business address") String verificationNotes,
        Instant createdAt,
        Instant updatedAt
) {
}
