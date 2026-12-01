package com.biharibazaar.api.issue.config;

import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.domain.OrderStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Issue reports under {@code app.issue}.
 *
 * @param reportWindow how long after delivery customers can report a problem
 * @param maxPhotos    for each report
 */
@Validated
@ConfigurationProperties(prefix = "app.issue")
public record IssueProperties(@NotNull Duration reportWindow, @Min(1) @Max(10) int maxPhotos) {

    /**
     * Until when problems with the order can be reported; empty when they cannot.
     */
    public Optional<Instant> deadline(CustomerOrder order) {
        return order.getStatus() == OrderStatus.DELIVERED && order.getDeliveredAt() != null
                ? Optional.of(order.getDeliveredAt().plus(reportWindow)) : Optional.empty();
    }
}
