package com.biharibazaar.api.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "DeliveryEstimate")
public record DeliveryEstimateResponse(
        @Schema(example = "7") int minBusinessDays,
        @Schema(example = "12") int maxBusinessDays,
        @Schema(example = "7–12 business days") String label
) {

    public static DeliveryEstimateResponse of(int min, int max) {
        return new DeliveryEstimateResponse(min, max, (min == max ? min : min + "–" + max) + " business days");
    }
}
