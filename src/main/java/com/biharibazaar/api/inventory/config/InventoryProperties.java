package com.biharibazaar.api.inventory.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.ZoneId;
import java.util.List;

/**
 * Inventory rules under {@code app.inventory}.
 *
 * @param businessTimeZone                warehouse calendar used for "today" in expiry rules
 * @param minRemainingShelfLifeDays       a batch is sellable only if it still has this many days left on the
 *                                        expected delivery date
 * @param deliveryTransitDays             expected days from dispatch in Bihar to delivery in the US
 * @param reservationTtl                  how long checkout holds stock before it is released
 * @param defaultLowStockThreshold        used for variants without their own threshold
 * @param nearExpiryDays                  batches expiring within this many days are reported as near expiry
 * @param adjustmentApprovalThresholdInr  adjustments worth more than this (|qty| x unit cost) need ADMIN approval
 * @param alertRecipients                 emails for the daily alert; empty means all active admins
 */
@Validated
@ConfigurationProperties(prefix = "app.inventory")
public record InventoryProperties(
        @NotNull ZoneId businessTimeZone,
        @Min(0) int minRemainingShelfLifeDays,
        @Min(0) int deliveryTransitDays,
        @NotNull Duration reservationTtl,
        @Min(0) int defaultLowStockThreshold,
        @Min(1) int nearExpiryDays,
        @NotNull BigDecimal adjustmentApprovalThresholdInr,
        @NotNull List<String> alertRecipients,
        @Valid @NotNull Jobs jobs,
        @Valid @NotNull OriginWarehouse originWarehouse
) {

    /**
     * @param enabled              scheduled jobs on/off (off in tests, which call the jobs directly)
     * @param releaseExpiredEvery  interval of the reservation clean-up
     * @param markExpiredCron      daily expiry sweep, business time zone
     * @param dailyAlertCron       daily low-stock and near-expiry email, business time zone
     */
    public record Jobs(boolean enabled, @NotNull Duration releaseExpiredEvery, @NotBlank String markExpiredCron,
                       @NotBlank String dailyAlertCron) {
    }

    /**
     * The ORIGIN warehouse created on first start when no warehouse with {@code code} exists.
     */
    public record OriginWarehouse(String code, String name, String addressLine1, String addressLine2, String city,
                                  String region, String postalCode, String countryCode, String timeZone,
                                  String contactName, String contactPhone, String contactEmail) {

        public boolean configured() {
            return code != null && !code.isBlank();
        }
    }
}
