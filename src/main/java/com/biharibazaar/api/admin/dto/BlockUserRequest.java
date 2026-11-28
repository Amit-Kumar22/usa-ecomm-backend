package com.biharibazaar.api.admin.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(name = "BlockUserRequest")
public record BlockUserRequest(
        @Schema(description = "Internal note, not shown to the customer", example = "Repeated chargebacks")
        @NotBlank @Size(max = 500) String reason
) {
}
