package com.biharibazaar.api.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "Parcel", description = "Weights in grams. chargeable = the larger of items + box and volumetric")
public record ParcelResponse(int itemsWeightG, int boxWeightG, int volumetricWeightG, int chargeableWeightG) {
}
