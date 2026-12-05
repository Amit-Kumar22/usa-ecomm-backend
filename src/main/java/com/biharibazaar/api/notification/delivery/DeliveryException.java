package com.biharibazaar.api.notification.delivery;

/**
 * A message could not be handed over. Temporary failures are tried again with backoff; permanent ones
 * (an invalid address, a refused number) are not.
 */
public class DeliveryException extends RuntimeException {

    private final boolean permanent;

    public DeliveryException(String message, boolean permanent, Throwable cause) {
        super(message, cause);
        this.permanent = permanent;
    }

    public DeliveryException(String message, boolean permanent) {
        this(message, permanent, null);
    }

    public boolean isPermanent() {
        return permanent;
    }
}
