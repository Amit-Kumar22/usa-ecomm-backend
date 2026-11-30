package com.biharibazaar.api.pricing.config;

import com.biharibazaar.api.shipping.domain.ServiceLevel;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.util.Set;

/**
 * Order-level pricing rules under {@code app.pricing}, in USD.
 *
 * @param packagingFee              charged once per order
 * @param freeShippingThreshold     goods value after all discounts from which shipping is free; blank = never
 * @param freeShippingServiceLevels service levels that can be free
 */
@Validated
@ConfigurationProperties(prefix = "app.pricing")
public record PricingProperties(@NotNull @DecimalMin("0.00") @Digits(integer = 6, fraction = 2) BigDecimal packagingFee,
                                @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal freeShippingThreshold,
                                @NotNull Set<ServiceLevel> freeShippingServiceLevels) {
}
