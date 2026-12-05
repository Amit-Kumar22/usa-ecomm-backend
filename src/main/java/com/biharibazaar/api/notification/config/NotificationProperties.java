package com.biharibazaar.api.notification.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Messaging settings under {@code app.notification}.
 *
 * @param brandName       shown in subjects and templates
 * @param supportEmail    reply-to and "contact us" address in templates
 * @param storefrontUrl   base URL of the customer web app (links in customer emails)
 * @param adminConsoleUrl base URL of the admin console (links in staff emails)
 * @param apiPublicUrl    public base URL of this API. When set, marketing emails carry a one-click
 *                        {@code List-Unsubscribe} header; blank otherwise
 * @param retention       how long sent messages and in-app notifications are kept
 * @param purgeCron       when old messages are deleted (UTC)
 */
@Validated
@ConfigurationProperties(prefix = "app.notification")
public record NotificationProperties(
        @NotBlank String brandName,
        @Valid @NotNull Mail mail,
        @NotBlank @Email String supportEmail,
        @NotBlank String storefrontUrl,
        @NotBlank String adminConsoleUrl,
        @NotBlank String resetPasswordPath,
        @NotBlank String staffInvitePath,
        String apiPublicUrl,
        @Valid @NotNull Brand brand,
        @Valid @NotNull Links links,
        @Valid @NotNull Delivery delivery,
        @Valid @NotNull Push push,
        @Valid @NotNull Sms sms,
        @NotNull Duration retention,
        @NotBlank String purgeCron
) {

    public boolean hasApiPublicUrl() {
        return apiPublicUrl != null && !apiPublicUrl.isBlank();
    }

    /**
     * @param provider SMTP (Spring Mail settings) or SES (Amazon SES API)
     */
    public record Mail(
            @NotBlank @Email String fromAddress,
            @NotBlank String fromName,
            @NotNull Provider provider,
            @Valid @NotNull Ses ses
    ) {
        public enum Provider {
            SMTP,
            SES
        }
    }

    /**
     * @param accessKey blank to use the default AWS credential chain (instance role, environment)
     */
    public record Ses(String region, String accessKey, String secretKey) {

        public boolean hasStaticCredentials() {
            return accessKey != null && !accessKey.isBlank() && secretKey != null && !secretKey.isBlank();
        }
    }

    /**
     * @param logoUrl absolute https URL of the logo shown in email headers; blank shows the brand name
     */
    public record Brand(
            String logoUrl,
            @NotBlank @Pattern(regexp = "#[0-9a-fA-F]{6}") String primaryColor,
            @NotBlank @Pattern(regexp = "#[0-9a-fA-F]{6}") String backgroundColor
    ) {
        public boolean hasLogo() {
            return logoUrl != null && !logoUrl.isBlank();
        }
    }

    /**
     * Storefront paths used in links. Ids are appended to the paths that end with a slash.
     */
    public record Links(
            @NotBlank String orderPath,
            @NotBlank String productPath,
            @NotBlank String cartPath,
            @NotBlank String unsubscribePath,
            @NotBlank String preferencesPath
    ) {
    }

    /**
     * @param dispatchEvery how often the job sends due messages and retries
     * @param maxAttempts  attempts before a message is marked FAILED
     * @param retryBase    wait after the first failure; doubled after each further one
     * @param retryMax     longest wait between attempts
     * @param sendingLease how long a claimed message is left alone before it is tried again
     * @param batchSize    messages sent per run of the job
     */
    public record Delivery(
            @NotNull Duration dispatchEvery,
            @Min(1) @Max(20) int maxAttempts,
            @NotNull Duration retryBase,
            @NotNull Duration retryMax,
            @NotNull Duration sendingLease,
            @Min(1) @Max(500) int batchSize
    ) {
    }

    public record Push(@Valid @NotNull Fcm fcm) {
    }

    /**
     * @param credentialsFile path of the Firebase service account JSON; blank disables push
     * @param projectId       blank to use the project of the service account
     */
    public record Fcm(String credentialsFile, String projectId, @NotBlank String apiUrl,
                      @NotNull Duration connectTimeout, @NotNull Duration readTimeout) {

        public boolean isConfigured() {
            return credentialsFile != null && !credentialsFile.isBlank();
        }
    }

    public record Sms(@Valid @NotNull Twilio twilio) {
    }

    /**
     * SMS is off unless the account SID, auth token and sender are all set.
     *
     * @param from a Twilio phone number in E.164, or a Messaging Service SID (starts with MG)
     */
    public record Twilio(String accountSid, String authToken, String from, @NotBlank String apiUrl,
                         @NotNull Duration connectTimeout, @NotNull Duration readTimeout) {

        public boolean isConfigured() {
            return accountSid != null && !accountSid.isBlank() && authToken != null && !authToken.isBlank()
                    && from != null && !from.isBlank();
        }
    }
}
