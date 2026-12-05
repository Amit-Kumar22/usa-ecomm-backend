package com.biharibazaar.api.notification.service;

import com.biharibazaar.api.notification.NotificationService.Recipient;
import com.biharibazaar.api.notification.config.NotificationProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import com.biharibazaar.api.settings.service.StoreSettingsProvider;
import org.thymeleaf.ITemplateEngine;
import com.biharibazaar.api.settings.service.StoreSettingsProvider;
import org.thymeleaf.context.Context;

import java.time.Clock;
import java.time.Year;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;

/**
 * Renders the Thymeleaf email templates in {@code templates/email/} with the brand settings.
 */
@Component
@RequiredArgsConstructor
public class EmailRenderer {

    private final ITemplateEngine templateEngine;
    private final NotificationProperties properties;
    private final Clock clock;
    private final StoreSettingsProvider storeSettings;

    /**
     * @param footer the unsubscribe link and postal address of a marketing email; null otherwise
     */
    public String render(Recipient recipient, Message.Email email, Footer footer) {
        Context context = new Context(Locale.US);
        context.setVariable("brandName", properties.brandName());
        context.setVariable("brand", properties.brand());
        context.setVariable("supportEmail", storeSettings.current().supportEmail());
        context.setVariable("storefrontUrl", properties.storefrontUrl());
        context.setVariable("name", recipient.name());
        context.setVariable("year", Year.now(clock.withZone(ZoneOffset.UTC)).getValue());
        context.setVariable("footer", footer);
        context.setVariables(email.variables());
        return templateEngine.process(email.view(), context);
    }

    /**
     * CAN-SPAM: marketing email must show a working opt-out and a valid postal address.
     */
    public record Footer(String unsubscribeUrl, String preferencesUrl, List<String> postalAddress) {
    }
}
