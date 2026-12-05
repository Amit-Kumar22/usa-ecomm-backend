package com.biharibazaar.api.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(name = "UnsubscribeRequest")
public record UnsubscribeRequest(
        @Schema(description = "The token query parameter of the unsubscribe link") @NotBlank @Size(max = 128) String token
) {
}
