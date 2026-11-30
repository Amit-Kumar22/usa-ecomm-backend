package com.biharibazaar.api.payment.config;

import com.biharibazaar.api.payment.domain.PaymentPlatform;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.List;

/**
 * Payment settings under {@code app.payment}. Without PayPal credentials the application still starts,
 * and payment endpoints answer 503. Live mode needs {@code allow-live=true} and complete settings;
 * otherwise startup fails.
 *
 * @param allowLive       safety switch for real money
 * @param alertRecipients who is told about orders that need review; empty means all active admins
 * @param captureLease    how long one capture attempt may take before another may check it and take over
 * @param reconcileEvery  interval of the reconciliation job
 * @param reconcileMinAge payments younger than this are left alone by the job
 * @param eventRetryEvery interval at which unprocessed webhook events are tried again
 */
@Validated
@ConfigurationProperties(prefix = "app.payment")
public record PaymentProperties(boolean allowLive, @NotNull List<String> alertRecipients, @NotNull Duration captureLease,
                                @NotNull Duration reconcileEvery, @NotNull Duration reconcileMinAge,
                                @NotNull Duration eventRetryEvery, @Valid @NotNull PayPal paypal) {

    public PaymentProperties {
        if (paypal != null && paypal.mode() == Mode.LIVE) {
            if (!allowLive) {
                throw new IllegalStateException("PAYPAL_MODE=live needs app.payment.allow-live=true (PAYMENT_ALLOW_LIVE)");
            }
            if (!paypal.hasCredentials() || isBlank(paypal.webhookId()) || !paypal.web().isHttps()) {
                throw new IllegalStateException("PAYPAL_MODE=live needs PAYPAL_CLIENT_ID, PAYPAL_CLIENT_SECRET, "
                        + "PAYPAL_WEBHOOK_ID, and https PAYPAL_RETURN_URL and PAYPAL_CANCEL_URL");
            }
        }
    }

    public enum Mode {
        SANDBOX("https://api-m.sandbox.paypal.com"),
        LIVE("https://api-m.paypal.com");

        private final String baseUrl;

        Mode(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String baseUrl() {
            return baseUrl;
        }
    }

    /**
     * @param brandName    shop name on the PayPal page
     * @param web          URLs for the website
     * @param android      deep links for the Android app
     * @param maxAttempts  tries per call; only network errors and 5xx answers are tried again
     * @param retryBackoff wait before the second try, doubled for each further one
     */
    public record PayPal(Mode mode, String clientId, String clientSecret, String webhookId,
                         @NotBlank @Size(max = 127) String brandName, @NotNull ReturnUrls web, @NotNull ReturnUrls android,
                         @NotNull Duration connectTimeout, @NotNull Duration readTimeout, @Min(1) @Max(5) int maxAttempts,
                         @NotNull Duration retryBackoff) {

        public PayPal {
            mode = mode == null ? Mode.SANDBOX : mode;
        }

        public boolean hasCredentials() {
            return !isBlank(clientId) && !isBlank(clientSecret);
        }

        public ReturnUrls urls(PaymentPlatform platform) {
            return platform == PaymentPlatform.ANDROID ? android : web;
        }

        /** Leaves out the credentials. */
        @Override
        public String toString() {
            return "PayPal[mode=" + mode + ", configured=" + hasCredentials() + "]";
        }
    }

    public record ReturnUrls(String returnUrl, String cancelUrl) {

        public boolean isComplete() {
            return !isBlank(returnUrl) && !isBlank(cancelUrl);
        }

        boolean isHttps() {
            return isComplete() && returnUrl.startsWith("https://") && cancelUrl.startsWith("https://");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
