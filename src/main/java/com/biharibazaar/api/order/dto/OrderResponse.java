package com.biharibazaar.api.order.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.order.domain.OrderPaymentStatus;
import com.biharibazaar.api.order.domain.OrderStatus;
import com.biharibazaar.api.shipping.domain.ServiceLevel;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(name = "Order")
public record OrderResponse(
        String publicId,
        @Schema(example = "ORD-2026-000001") String orderNumber,
        @Schema(example = "PENDING_PAYMENT") OrderStatus status,
        @Schema(description = "How much was paid or refunded", example = "UNPAID") OrderPaymentStatus paymentStatus,
        List<OrderItemResponse> items,
        ShippingAddressResponse shippingAddress,
        ServiceLevel serviceLevel,
        DeliveryEstimateResponse deliveryEstimate,
        String couponCode,
        PricingResponse pricing,
        ParcelResponse parcel,
        @Schema(example = "DDP") String incoterm,
        Instant createdAt,
        @Schema(description = "What is needed to start the payment; null once the order can no longer be paid") Payment payment
) {

    @Schema(name = "OrderPayment")
    public record Payment(
            @Schema(description = "Order publicId") String orderId,
            @Schema(example = "ORD-2026-000001") String orderNumber,
            MoneyResponse amount,
            @Schema(description = "Pay before this time; then the stock is released and the order expires") Instant expiresAt
    ) {
    }
}
