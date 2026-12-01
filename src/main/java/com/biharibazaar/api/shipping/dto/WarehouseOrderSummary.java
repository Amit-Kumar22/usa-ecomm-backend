package com.biharibazaar.api.shipping.dto;

import com.biharibazaar.api.order.domain.OrderStatus;
import com.biharibazaar.api.shipping.domain.ServiceLevel;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "WarehouseOrderSummary")
public record WarehouseOrderSummary(String orderId, String orderNumber, OrderStatus orderStatus, ServiceLevel serviceLevel,
                                    @Schema(example = "NJ") String shipToState, Instant paidAt) {
}
