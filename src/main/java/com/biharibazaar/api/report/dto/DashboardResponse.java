package com.biharibazaar.api.report.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Schema(name = "Dashboard", description = "Sales count orders by the day they were paid; ordersByStatus and conversion "
        + "count orders by the day they were placed. Refreshed at most once a minute.")
public record DashboardResponse(
        LocalDate from,
        LocalDate to,
        @Schema(example = "America/New_York") String timeZone,
        Instant generatedAt,
        @Schema(description = "Totals of orders paid in the period") MoneyResponse revenue,
        @Schema(description = "Refunds completed in the period") MoneyResponse refunds,
        @Schema(description = "revenue minus refunds") MoneyResponse netRevenue,
        @Schema(description = "Orders paid in the period") long orders,
        @Schema(description = "revenue / orders; null without orders") MoneyResponse averageOrderValue,
        @Schema(description = "Customer accounts created in the period") long newCustomers,
        Conversion conversion,
        List<TopProduct> topProducts,
        List<Breakdown> ordersByStatus,
        @Schema(description = "Paid orders by US state") List<Breakdown> ordersByState,
        Stock stock,
        @Schema(description = "Issue reports waiting for a decision (all time)") long pendingIssueReports
) {

    @Schema(name = "DashboardConversion", description = "Of the orders placed in the period, how many were paid")
    public record Conversion(long placed, long paid, @Schema(description = "Null without orders", example = "62.5")
                             BigDecimal ratePercent) {
    }

    @Schema(name = "DashboardTopProduct")
    public record TopProduct(String productId, String name, long units, MoneyResponse revenue) {
    }

    @Schema(name = "DashboardBreakdown")
    public record Breakdown(@Schema(description = "Order status or state code") String key, long orders,
                            MoneyResponse amount) {
    }

    @Schema(name = "DashboardStock", description = "Now, not for the period")
    public record Stock(@Schema(description = "SKUs at or below their low-stock threshold") long lowStock,
                        @Schema(description = "Batches with stock expiring soon") long nearExpiry,
                        @Schema(description = "The near-expiry window in days") int nearExpiryDays) {
    }
}
