package com.biharibazaar.api.notification.service;

import com.biharibazaar.api.notification.domain.InAppReference;
import com.biharibazaar.api.notification.domain.NotificationTemplate;

import java.util.Map;
import java.util.Objects;

/**
 * One message in all its forms. A part left null is not sent on that channel.
 *
 * @param dedupKey identifies the business event; null for messages that may be sent again (codes, links)
 */
public record Message(NotificationTemplate template, String dedupKey, Email email, Push push, Sms sms, InApp inApp) {

    public Message {
        Objects.requireNonNull(template);
    }

    public static Builder of(NotificationTemplate template, String dedupKey) {
        return new Builder(template, dedupKey);
    }

    /**
     * @param view Thymeleaf template under {@code templates/}, e.g. {@code email/order-shipped}
     */
    public record Email(String subject, String view, Map<String, Object> variables) {
    }

    public record Push(String title, String body, Map<String, String> data) {
    }

    public record Sms(String text) {
    }

    public record InApp(String title, String body, String link, InAppReference referenceType, String referenceId) {
    }

    public static final class Builder {

        private final NotificationTemplate template;
        private final String dedupKey;
        private Email email;
        private Push push;
        private Sms sms;
        private InApp inApp;

        private Builder(NotificationTemplate template, String dedupKey) {
            this.template = template;
            this.dedupKey = dedupKey;
        }

        public Builder email(String subject, String view, Map<String, Object> variables) {
            this.email = new Email(subject, view, variables);
            return this;
        }

        public Builder push(String title, String body, Map<String, String> data) {
            this.push = new Push(title, body, data);
            return this;
        }

        public Builder sms(String text) {
            this.sms = new Sms(text);
            return this;
        }

        public Builder inApp(String title, String body, String link, InAppReference referenceType, String referenceId) {
            this.inApp = new InApp(title, body, link, referenceType, referenceId);
            return this;
        }

        public Message build() {
            return new Message(template, dedupKey, email, push, sms, inApp);
        }
    }
}
