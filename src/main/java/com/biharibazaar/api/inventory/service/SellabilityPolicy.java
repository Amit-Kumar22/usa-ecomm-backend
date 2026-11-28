package com.biharibazaar.api.inventory.service;

import com.biharibazaar.api.inventory.config.InventoryProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;

/**
 * Food shelf-life rule: a batch may be sold only if, on the expected delivery date (today in the
 * warehouse time zone + transit days), it still has at least the minimum remaining shelf life.
 * Equivalently, its expiry date must be on or after {@link #cutoffDate()}.
 */
@Component
@RequiredArgsConstructor
public class SellabilityPolicy {

    private final InventoryProperties properties;
    private final Clock clock;

    public LocalDate today() {
        return LocalDate.now(clock.withZone(properties.businessTimeZone()));
    }

    public LocalDate expectedDeliveryDate() {
        return today().plusDays(properties.deliveryTransitDays());
    }

    public LocalDate cutoffDate() {
        return expectedDeliveryDate().plusDays(properties.minRemainingShelfLifeDays());
    }
}
