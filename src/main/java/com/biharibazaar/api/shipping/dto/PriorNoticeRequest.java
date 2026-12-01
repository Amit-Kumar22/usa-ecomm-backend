package com.biharibazaar.api.shipping.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

@Schema(name = "PriorNoticeRequest")
public record PriorNoticeRequest(
        @Schema(description = "Confirmation number of the US FDA Prior Notice for this parcel")
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9-]{6,32}$", message = "must be 6-32 letters, digits or dashes")
        String confirmationNumber
) {
}
