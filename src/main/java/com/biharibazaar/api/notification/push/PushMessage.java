package com.biharibazaar.api.notification.push;

import java.util.Map;

/**
 * @param data string pairs the app reads to open the right screen, e.g. {@code type} and {@code orderId}
 */
public record PushMessage(String title, String body, Map<String, String> data) {

    public PushMessage {
        data = data == null ? Map.of() : Map.copyOf(data);
    }
}
