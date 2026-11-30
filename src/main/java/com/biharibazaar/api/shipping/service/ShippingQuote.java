package com.biharibazaar.api.shipping.service;

import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.shipping.config.ShippingProperties;
import com.biharibazaar.api.shipping.domain.ServiceLevel;

/**
 * @param provider which provider gave the price, e.g. {@code RATE_TABLE}
 * @param zone     the provider's zone, if it has one
 */
public record ShippingQuote(String provider, ServiceLevel serviceLevel, String zone, Money price,
                            ShippingProperties.DeliveryEstimate estimate) {
}
