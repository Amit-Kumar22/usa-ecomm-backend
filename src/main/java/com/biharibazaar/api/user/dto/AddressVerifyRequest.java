package com.biharibazaar.api.user.dto;

import com.biharibazaar.api.common.validation.ValidationPatterns;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(name = "AddressVerifyRequest", description = "The address lines to check with USPS before saving")
public record AddressVerifyRequest(
        @Schema(example = "1600 Pennsylvania Ave NW") @NotBlank @Size(max = 100) String line1,
        @Schema(example = "Apt 4B") @Size(max = 100) String line2,
        @Schema(example = "Washington") @NotBlank @Size(max = 64) String city,
        @Schema(example = "DC") @NotBlank
        @Pattern(regexp = ValidationPatterns.US_STATE_CODE, message = "must be a two-letter USPS state code") String state,
        @Schema(example = "20500") @NotBlank
        @Pattern(regexp = ValidationPatterns.US_ZIP, message = "must be a 5-digit ZIP or ZIP+4") String zip
) {
}
