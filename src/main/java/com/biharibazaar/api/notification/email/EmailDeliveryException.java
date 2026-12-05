package com.biharibazaar.api.notification.email;

import com.biharibazaar.api.notification.delivery.DeliveryException;

public class EmailDeliveryException extends DeliveryException {

    public EmailDeliveryException(String message, Throwable cause) {
        super(message, false, cause);
    }

    public EmailDeliveryException(String message, boolean permanent, Throwable cause) {
        super(message, permanent, cause);
    }
}
