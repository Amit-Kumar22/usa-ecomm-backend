package com.biharibazaar.api.order.config;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.Duration;

/**
 * Checkout rules under {@code app.order}.
 *
 * @param minOrderValue      least goods value (selling prices, before a coupon) in USD; 0 = no minimum
 * @param maxWeightG         heaviest package accepted, including the box
 * @param maxPendingPerUser  most unpaid orders one user can have, so that nobody can tie up the stock
 * @param idempotencyKeyTtl  how long Idempotency-Key results are kept
 * @param expireUnpaidEvery  interval of the job that expires unpaid orders
 * @param purgeKeysCron      when expired idempotency keys are deleted (UTC)
 */
@Validated
@ConfigurationProperties(prefix = "app.order")
public record OrderProperties(@NotNull @DecimalMin("0.00") @Digits(integer = 6, fraction = 2) BigDecimal minOrderValue,
                              @Min(1) int maxWeightG, @Min(1) int maxPendingPerUser,
                              @NotNull Duration idempotencyKeyTtl, @NotNull Duration expireUnpaidEvery,
                              @NotBlank String purgeKeysCron) {
}
