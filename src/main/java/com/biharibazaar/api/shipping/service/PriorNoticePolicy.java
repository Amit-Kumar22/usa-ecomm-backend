package com.biharibazaar.api.shipping.service;

import com.biharibazaar.api.shipping.config.FulfilmentProperties;
import com.biharibazaar.api.shipping.domain.Shipment;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Food sent to the USA needs an FDA Prior Notice. HS chapters 01 to 24 cover animal, plant and food
 * products.
 */
@Component
@RequiredArgsConstructor
public class PriorNoticePolicy {

    private static final int LAST_FOOD_CHAPTER = 24;

    private final FulfilmentProperties properties;

    public boolean isRequired(Shipment shipment) {
        return properties.requirePriorNotice()
                && shipment.getItems().stream().anyMatch(item -> isFood(item.getOrderItem().getHsCode()));
    }

    static boolean isFood(String hsCode) {
        return Integer.parseInt(hsCode.substring(0, 2)) <= LAST_FOOD_CHAPTER;
    }
}
