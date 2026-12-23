package com.biharibazaar.api.preorder.dto;

import com.biharibazaar.api.preorder.domain.PreorderHoldStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.time.LocalDate;

@Schema(name = "PreorderHold", description = "Pre-ordered units of an order. CONFIRMED: paid, waiting for stock; "
        + "ALLOCATED: stock is set aside and the order can be packed")
public record PreorderHoldResponse(String orderId, String orderNumber, String variantId, String sku, String productName,
                                   String variantName, int quantity, PreorderHoldStatus status, LocalDate shipsOn,
                                   Instant createdAt, Instant allocatedAt) {
}
