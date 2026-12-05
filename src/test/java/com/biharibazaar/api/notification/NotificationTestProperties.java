package com.biharibazaar.api.notification;

import com.biharibazaar.api.notification.config.NotificationProperties;

import java.time.Duration;

public final class NotificationTestProperties {

    private NotificationTestProperties() {
    }

    public static NotificationProperties create(String apiPublicUrl) {
        return new NotificationProperties("Bihari Bazaar",
                new NotificationProperties.Mail("no-reply@example.com", "Bihari Bazaar",
                        NotificationProperties.Mail.Provider.SMTP, new NotificationProperties.Ses("us-east-1", null, null)),
                "support@example.com", "https://shop.example.com", "https://admin.example.com", "/reset-password",
                "/accept-invite", apiPublicUrl,
                new NotificationProperties.Brand(null, "#8a3b12", "#f6f1e9"),
                new NotificationProperties.Links("/account/orders/", "/products/", "/cart", "/unsubscribe",
                        "/account/notifications"),
                new NotificationProperties.Delivery(Duration.ofSeconds(30), 6, Duration.ofSeconds(30), Duration.ofHours(1),
                        Duration.ofMinutes(5), 50),
                new NotificationProperties.Push(new NotificationProperties.Fcm(null, null, "https://fcm.googleapis.com",
                        Duration.ofSeconds(5), Duration.ofSeconds(10))),
                new NotificationProperties.Sms(new NotificationProperties.Twilio(null, null, null, "https://api.twilio.com",
                        Duration.ofSeconds(5), Duration.ofSeconds(10))),
                Duration.ofDays(180), "0 15 4 * * *");
    }
}
