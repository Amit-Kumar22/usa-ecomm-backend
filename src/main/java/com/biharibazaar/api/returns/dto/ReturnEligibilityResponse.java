package com.biharibazaar.api.returns.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(name = "ReturnEligibility")
public record ReturnEligibilityResponse(boolean eligible,
                                        @Schema(description = "Why not, when eligible is false") String reason,
                                        Instant deadline, List<Item> items, ReturnSettingsResponse rules) {

    public record Item(String itemId, String productName, String variantName, boolean returnable,
                       @Schema(description = "Units that can still be returned") int maxQuantity) {
    }
}
