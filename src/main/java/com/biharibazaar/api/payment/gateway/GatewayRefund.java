package com.biharibazaar.api.payment.gateway;

import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.payment.domain.RefundStatus;

/**
 * @param reference our refund publicId; null for refunds made in the provider's dashboard
 */
public record GatewayRefund(String id, RefundStatus status, Money amount, String reference, String reason) {
}
