package com.biharibazaar.api.shipping.config;

import com.biharibazaar.api.shipping.domain.ServiceLevel;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.List;
import java.util.Map;

/**
 * Packaging and delivery rules under {@code app.shipping}.
 *
 * @param boxWeightG        weight of the box and packing material added to every order
 * @param volumetricDivisor courier divisor: volumetric kg = L x W x H (cm) / divisor
 * @param deliveryEstimates business days from order to delivery for each service level; every level is required
 */
@Validated
@ConfigurationProperties(prefix = "app.shipping")
public record ShippingProperties(@Min(0) @Max(50000) int boxWeightG, @Min(1) int volumetricDivisor,
                                 @NotNull Map<ServiceLevel, @Valid DeliveryEstimate> deliveryEstimates) {

    public ShippingProperties {
        if (deliveryEstimates == null || !deliveryEstimates.keySet().containsAll(List.of(ServiceLevel.values()))) {
            throw new IllegalArgumentException("app.shipping.delivery-estimates needs every service level");
        }
    }

    public record DeliveryEstimate(@Min(1) int minBusinessDays, @Min(1) int maxBusinessDays) {

        public DeliveryEstimate {
            if (minBusinessDays > maxBusinessDays) {
                throw new IllegalArgumentException("minBusinessDays must not be greater than maxBusinessDays");
            }
        }
    }
}
