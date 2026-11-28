package com.biharibazaar.api.user.dto;

import com.biharibazaar.api.common.validation.ValidationPatterns;
import com.biharibazaar.api.user.domain.AddressType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(name = "AddressRequest", description = "US delivery address")
public record AddressRequest(
        @Schema(example = "HOME") @NotNull AddressType addressType,
        @Schema(example = "Asha Kumari") @NotBlank @Size(max = 120) String fullName,
        @Schema(description = "US number in E.164, used by the courier", example = "+14155550123")
        @NotBlank
        @Pattern(regexp = ValidationPatterns.US_E164_PHONE, message = "must be a US phone number in E.164 format, e.g. +14155550123")
        String phone,
        @Schema(example = "1600 Amphitheatre Pkwy") @NotBlank @Size(max = 100) String line1,
        @Schema(example = "Apt 4B") @Size(max = 100) String line2,
        @Schema(example = "Mountain View") @NotBlank @Size(max = 64) String city,
        @Schema(description = "USPS two-letter code", example = "CA")
        @NotBlank @Pattern(regexp = ValidationPatterns.US_STATE_CODE, message = "must be a two-letter USPS state code")
        String state,
        @Schema(description = "5-digit ZIP or ZIP+4", example = "94043")
        @NotBlank @Pattern(regexp = ValidationPatterns.US_ZIP, message = "must be a 5-digit ZIP or ZIP+4")
        String zip,
        @Schema(description = "Make this the default address", example = "true") Boolean defaultAddress
) {
}
