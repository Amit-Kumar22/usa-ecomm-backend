package com.biharibazaar.api.shipping.dto;

import com.biharibazaar.api.common.validation.ValidationPatterns;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Set;

@Schema(name = "ShippingZoneRequest")
public record ShippingZoneRequest(
        @Schema(description = "Cannot be changed after creation", example = "US-EAST")
        @NotBlank @Pattern(regexp = "^[A-Z0-9][A-Z0-9-]{1,31}$", message = "must be 2-32 capital letters, digits or dashes")
        String code,
        @Schema(example = "East Coast") @NotBlank @Size(max = 120) String name,
        @Schema(description = "USPS codes of shippable states; each state can be in one zone", example = "[\"NY\", \"NJ\"]")
        @NotNull @Size(max = 60) Set<@NotBlank @Pattern(regexp = ValidationPatterns.US_STATE_CODE) String> states,
        @Schema(description = "Default true", example = "true") Boolean active
) {
}
