package com.biharibazaar.api.returns.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.returns.domain.RefundMethod;
import com.biharibazaar.api.returns.domain.ReturnReason;
import com.biharibazaar.api.returns.domain.ReturnStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(name = "Return")
public record ReturnResponse(String returnId, String orderId, String orderNumber, ReturnStatus status,
                             ReturnReason reason, String comment, RefundMethod refundMethod, List<Item> items,
                             @Schema(description = "Items after discounts, with their sales tax") MoneyResponse itemsValue,
                             MoneyResponse restockingFee, MoneyResponse returnShippingFee,
                             @Schema(description = "Expected refund before it is made") MoneyResponse expectedRefund,
                             @Schema(description = "What was refunded") MoneyResponse refunded,
                             String staffNote, boolean hasLabel, String returnCarrier, String returnTracking,
                             Instant createdAt, Instant approvedAt, Instant customerShippedAt, Instant receivedAt,
                             Instant refundedAt,
                             @Schema(description = "Staff only: who decided last") String decidedBy) {

    public record Item(String itemId, String sku, String productName, String variantName, int quantity) {
    }
}
