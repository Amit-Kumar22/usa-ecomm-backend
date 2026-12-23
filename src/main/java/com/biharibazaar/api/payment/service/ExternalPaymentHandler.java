package com.biharibazaar.api.payment.service;

import com.biharibazaar.api.payment.gateway.GatewayEvent;

/**
 * PayPal payments that are not for a shop order, such as gift card purchases. Their webhook events go here
 * instead of failing to find an order payment.
 */
public interface ExternalPaymentHandler {

    /** True when the event's PayPal order or capture belongs to this handler. */
    boolean owns(GatewayEvent event);

    void handle(GatewayEvent event);
}
