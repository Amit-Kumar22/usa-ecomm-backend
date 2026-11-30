package com.biharibazaar.api.shipping.service;

import java.util.List;

/**
 * Prices international shipping from the origin warehouse to a US address. The rate table is the
 * current implementation; a live carrier or aggregator can replace it without changing checkout.
 */
public interface ShippingRateProvider {

    /**
     * @return one quote per available service level; empty when the address or weight is not served
     */
    List<ShippingQuote> quotes(ShippingQuoteRequest request);
}
