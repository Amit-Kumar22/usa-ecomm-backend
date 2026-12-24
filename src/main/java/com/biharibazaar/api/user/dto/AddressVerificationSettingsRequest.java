package com.biharibazaar.api.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record AddressVerificationSettingsRequest(
        @Schema(description = "Check addresses with USPS when they are saved") @NotNull Boolean enabled,
        @Schema(description = "Refuse addresses USPS cannot deliver to (not found, missing or wrong unit). "
                + "When USPS is unavailable addresses are always accepted") @NotNull Boolean requireDeliverable
) {
}
