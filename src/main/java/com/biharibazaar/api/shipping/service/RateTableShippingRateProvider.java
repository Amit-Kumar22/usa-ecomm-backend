package com.biharibazaar.api.shipping.service;

import com.biharibazaar.api.shipping.config.ShippingProperties;
import com.biharibazaar.api.shipping.domain.ServiceLevel;
import com.biharibazaar.api.shipping.domain.ShippingRate;
import com.biharibazaar.api.shipping.repository.ShippingRateRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Prices shipments from the admin-managed zones and weight slabs.
 */
@Service
@RequiredArgsConstructor
public class RateTableShippingRateProvider implements ShippingRateProvider {

    private static final String PROVIDER = "RATE_TABLE";

    private final ShippingRateRepository rateRepository;
    private final ShippingProperties properties;

    @Override
    @Transactional(readOnly = true)
    public List<ShippingQuote> quotes(ShippingQuoteRequest request) {
        Map<ServiceLevel, ShippingQuote> quotes = new EnumMap<>(ServiceLevel.class);
        // Smallest slab first, so the first one seen for a level is the one that applies.
        for (ShippingRate rate : rateRepository.findCovering(request.stateCode(), request.parcel().chargeableWeightG())) {
            quotes.putIfAbsent(rate.getServiceLevel(), new ShippingQuote(PROVIDER, rate.getServiceLevel(),
                    rate.getZone().getCode(), rate.getPrice(), properties.deliveryEstimates().get(rate.getServiceLevel())));
        }
        return List.copyOf(quotes.values());
    }
}
