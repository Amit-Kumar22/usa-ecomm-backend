package com.biharibazaar.api.report.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.time.ZoneId;

/**
 * Dashboard and reports under {@code app.report}.
 *
 * @param timeZone          days start at midnight here
 * @param dashboardCacheTtl how long a dashboard answer is reused
 * @param topProducts       how many best sellers the dashboard lists
 * @param maxRangeDays      longest custom range
 * @param maxRows           most rows one report may have
 */
@Validated
@ConfigurationProperties(prefix = "app.report")
public record ReportProperties(@NotNull ZoneId timeZone, @NotNull Duration dashboardCacheTtl,
                               @Min(1) @Max(50) int topProducts, @Min(1) @Max(1100) int maxRangeDays,
                               @Min(100) @Max(1_000_000) int maxRows) {
}
