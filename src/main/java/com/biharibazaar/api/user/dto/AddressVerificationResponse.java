package com.biharibazaar.api.user.dto;

import com.biharibazaar.api.user.domain.AddressCheckStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(name = "AddressVerification", description = "What USPS said about an address")
public record AddressVerificationResponse(
        @Schema(description = "VERIFIED, NEEDS_UNIT, BAD_UNIT, NOT_FOUND, UNAVAILABLE or NOT_CHECKED") AddressCheckStatus status,
        @Schema(description = "Short text to show the customer") String message,
        @Schema(description = "The address as typed, tidied") Lines entered,
        @Schema(description = "USPS's standard form; empty when USPS did not find the building") Lines suggested,
        @Schema(description = "True when the suggestion differs from what was typed (more than an added ZIP+4)") boolean changed,
        @Schema(description = "Saving this address would be refused (admin setting)") boolean wouldBeRejected,
        boolean business,
        boolean vacant,
        @Schema(description = "A private mailbox, e.g. at a UPS Store") boolean privateMailbox,
        @Schema(description = "Extra notes from USPS") List<String> notes
) {

    public record Lines(String line1, String line2, String city, String state, String zip) {
    }
}
