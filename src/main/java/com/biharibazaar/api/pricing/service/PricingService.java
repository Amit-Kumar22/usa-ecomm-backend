package com.biharibazaar.api.pricing.service;

import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.shipping.domain.ServiceLevel;

public interface PricingService {

    /**
     * Prices an order. Must run in a transaction.
     *
     * @throws com.biharibazaar.api.common.error.BusinessRuleException when the coupon cannot be used, or
     *                                                                 duties are not configured
     */
    PriceBreakdown price(PricingRequest request);

    /**
     * The shipping fee after the free-shipping rule.
     *
     * @param goods goods value after all discounts
     */
    Money shippingFee(ServiceLevel level, Money providerPrice, Money goods);
}
