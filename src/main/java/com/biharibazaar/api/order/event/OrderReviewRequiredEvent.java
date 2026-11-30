package com.biharibazaar.api.order.event;

import com.biharibazaar.api.order.domain.OrderReviewReason;

public record OrderReviewRequiredEvent(String orderId, String orderNumber, OrderReviewReason reason, String paymentId) {
}
