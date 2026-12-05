package com.biharibazaar.api.notification.delivery;

/**
 * @param reason why nothing was sent; null when it was
 */
public record DeliveryOutcome(boolean sent, String reason) {

    public static DeliveryOutcome delivered() {
        return new DeliveryOutcome(true, null);
    }

    public static DeliveryOutcome skipped(String reason) {
        return new DeliveryOutcome(false, reason);
    }
}
