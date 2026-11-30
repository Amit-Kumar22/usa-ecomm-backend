package com.biharibazaar.api.payment.service;

import java.util.Map;

public interface PaymentWebhookService {

    /**
     * Verifies and stores a webhook, then starts processing it in the background. Repeated events are
     * ignored.
     *
     * @param headers by lower-case name
     */
    void receive(Map<String, String> headers, byte[] rawBody);
}
