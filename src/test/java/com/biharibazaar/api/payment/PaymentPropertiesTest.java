package com.biharibazaar.api.payment;

import com.biharibazaar.api.payment.config.PaymentProperties;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentPropertiesTest {

    private static final PaymentProperties.ReturnUrls HTTPS =
            new PaymentProperties.ReturnUrls("https://shop/return", "https://shop/cancel");

    @Test
    void liveModeNeedsTheSafetySwitchAndCompleteSettings() {
        assertThatThrownBy(() -> properties(false, paypal(PaymentProperties.Mode.LIVE, "secret", "WH", HTTPS)))
                .hasMessageContaining("allow-live");
        assertThatThrownBy(() -> properties(true, paypal(PaymentProperties.Mode.LIVE, "", "WH", HTTPS)))
                .hasMessageContaining("PAYPAL_CLIENT_SECRET");
        assertThatThrownBy(() -> properties(true, paypal(PaymentProperties.Mode.LIVE, "secret", "", HTTPS)))
                .hasMessageContaining("PAYPAL_WEBHOOK_ID");
        assertThatThrownBy(() -> properties(true, paypal(PaymentProperties.Mode.LIVE, "secret", "WH",
                new PaymentProperties.ReturnUrls("http://shop/return", "https://shop/cancel")))).hasMessageContaining("https");

        PaymentProperties live = properties(true, paypal(PaymentProperties.Mode.LIVE, "secret", "WH", HTTPS));
        assertThat(live.paypal().mode().baseUrl()).isEqualTo("https://api-m.paypal.com");
    }

    @Test
    void sandboxIsTheDefaultStartsWithoutCredentialsAndNeverPrintsThem() {
        PaymentProperties.PayPal empty = paypal(null, "", "", new PaymentProperties.ReturnUrls("", ""));
        assertThat(properties(false, empty).paypal().mode().baseUrl()).isEqualTo("https://api-m.sandbox.paypal.com");
        assertThat(empty.hasCredentials()).isFalse();
        assertThat(properties(false, paypal(null, "top-secret", "WH", HTTPS)).toString()).doesNotContain("top-secret", "client");
    }

    private static PaymentProperties properties(boolean allowLive, PaymentProperties.PayPal paypal) {
        return new PaymentProperties(allowLive, List.of(), Duration.ofMinutes(5), Duration.ofMinutes(15),
                Duration.ofMinutes(5), Duration.ofMinutes(1), paypal);
    }

    private static PaymentProperties.PayPal paypal(PaymentProperties.Mode mode, String secret, String webhookId,
                                                   PaymentProperties.ReturnUrls urls) {
        return new PaymentProperties.PayPal(mode, "client", secret, webhookId, "Bihari Bazaar", urls, urls,
                Duration.ofSeconds(1), Duration.ofSeconds(1), 3, Duration.ofMillis(1));
    }
}
