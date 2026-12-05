package com.biharibazaar.api.notification.delivery;

import java.util.Map;

/**
 * What is stored (encrypted) for each channel, as JSON.
 */
public final class MessageContent {

    private MessageContent() {
    }

    public record EmailContent(String html, Map<String, String> headers) {
    }

    public record PushContent(String title, String body, Map<String, String> data) {
    }

    public record SmsContent(String text) {
    }
}
