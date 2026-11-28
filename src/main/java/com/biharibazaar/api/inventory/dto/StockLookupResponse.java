package com.biharibazaar.api.inventory.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(name = "StockLookup")
public record StockLookupResponse(
        StockSummaryResponse summary,
        String barcode,
        List<BatchResponse> batches
) {
}
