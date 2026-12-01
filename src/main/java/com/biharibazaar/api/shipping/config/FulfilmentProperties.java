package com.biharibazaar.api.shipping.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Warehouse rules under {@code app.fulfilment}.
 *
 * @param requirePriorNotice parcels with food (HS chapters 01-24) need an FDA Prior Notice number before
 *                           they can be shipped
 */
@Validated
@ConfigurationProperties(prefix = "app.fulfilment")
public record FulfilmentProperties(boolean requirePriorNotice) {
}
