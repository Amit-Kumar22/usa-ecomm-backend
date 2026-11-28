package com.biharibazaar.api.notification.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Transactional messaging settings under {@code app.notification}.
 *
 * @param brandName       shown in subjects and templates
 * @param supportEmail    reply-to and "contact us" address in templates
 * @param storefrontUrl   base URL of the customer web app (links in customer emails)
 * @param adminConsoleUrl base URL of the admin console (links in staff emails)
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
        @NotBlank String staffInvitePath
) {

    public record Mail(
            @NotBlank @Email String fromAddress,
            @NotBlank String fromName
    ) {
    }
}
