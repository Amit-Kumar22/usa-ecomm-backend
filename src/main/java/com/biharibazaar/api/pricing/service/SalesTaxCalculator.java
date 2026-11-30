package com.biharibazaar.api.pricing.service;

import com.biharibazaar.api.common.money.Money;

/**
 * Estimates US sales tax. A tax API can replace the configured rules without changing pricing.
 */
public interface SalesTaxCalculator {

    Money calculate(TaxableOrder order);

    /**
     * @param goods               goods after all discounts
     * @param shippingAndHandling shipping and packaging charged to the customer
     * @param dutiesAndFees       import duties and customs fees
     */
    record TaxableOrder(String stateCode, String zip, Money goods, Money shippingAndHandling, Money dutiesAndFees) {
    }
}
