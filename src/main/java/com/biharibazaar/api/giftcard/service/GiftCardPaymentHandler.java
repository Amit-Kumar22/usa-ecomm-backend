package com.biharibazaar.api.giftcard.service;

import com.biharibazaar.api.giftcard.domain.GiftCardPurchase;
import com.biharibazaar.api.giftcard.repository.GiftCardPurchaseRepository;
import com.biharibazaar.api.payment.gateway.GatewayEvent;
import com.biharibazaar.api.payment.gateway.PaymentGateway;
import com.biharibazaar.api.payment.service.ExternalPaymentHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * PayPal webhooks for gift card purchases: approval captures (even when the buyer closed the page), refunds and
 * reversals disable the card.
 */
@Component
@RequiredArgsConstructor
public class GiftCardPaymentHandler implements ExternalPaymentHandler {

    private final GiftCardPurchaseRepository purchases;
    private final GiftCardPurchaseService purchaseService;
    private final PaymentGateway gateway;

    @Override
    public boolean owns(GatewayEvent event) {
        return find(event).isPresent();
    }

    @Override
    public void handle(GatewayEvent event) {
        GiftCardPurchase purchase = find(event).orElseThrow();
        switch (event.type()) {
            case ORDER_APPROVED -> purchaseService.captureAndIssue(purchase.getId());
            case CAPTURE_CHANGED -> purchaseService.finish(purchase.getId(),
                    gateway.getPaymentStatus(purchase.getPaypalOrderId()));
            case CAPTURE_REFUNDED, CAPTURE_REVERSED -> purchaseService.refundedAtPayPal(purchase.getId());
            case OTHER -> {
            }
        }
    }

    private Optional<GiftCardPurchase> find(GatewayEvent event) {
        return Optional.ofNullable(event.gatewayOrderId()).flatMap(purchases::findByPaypalOrderId)
                .or(() -> Optional.ofNullable(event.captureId()).flatMap(purchases::findByPaypalCaptureId));
    }
}
