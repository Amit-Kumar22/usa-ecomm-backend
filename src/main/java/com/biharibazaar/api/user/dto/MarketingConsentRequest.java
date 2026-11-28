package com.biharibazaar.api.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(name = "MarketingConsentRequest")
public record MarketingConsentRequest(
        @Schema(description = "Whether the user agrees to receive marketing email", example = "true")
        @NotNull Boolean optIn
) {
}
