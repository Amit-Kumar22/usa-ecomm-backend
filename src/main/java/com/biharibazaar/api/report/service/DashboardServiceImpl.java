package com.biharibazaar.api.report.service;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.common.money.Currencies;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.inventory.config.InventoryProperties;
import com.biharibazaar.api.inventory.repository.InventoryReportRepository;
import com.biharibazaar.api.inventory.repository.StockBatchRepository;
import com.biharibazaar.api.inventory.service.SellabilityPolicy;
import com.biharibazaar.api.report.config.ReportProperties;
import com.biharibazaar.api.report.domain.RangePreset;
import com.biharibazaar.api.report.domain.ReportPeriod;
import com.biharibazaar.api.report.dto.DashboardResponse;
import com.biharibazaar.api.report.repository.DashboardQueries;
import com.biharibazaar.api.security.Role;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static com.biharibazaar.api.report.service.ReportBuilder.percent;

@Service
public class DashboardServiceImpl implements DashboardService {

    private final DashboardQueries queries;
    private final ReportPeriods periods;
    private final InventoryReportRepository inventoryReport;
    private final StockBatchRepository batches;
    private final SellabilityPolicy sellability;
    private final InventoryProperties inventoryProperties;
    private final ReportProperties properties;
    private final TransactionTemplate readOnly;
    private final Clock clock;
    private final Cache<ReportPeriod, DashboardResponse> cache;

    public DashboardServiceImpl(DashboardQueries queries, ReportPeriods periods, InventoryReportRepository inventoryReport,
                                StockBatchRepository batches, SellabilityPolicy sellability,
                                InventoryProperties inventoryProperties, ReportProperties properties,
                                TransactionTemplate transactions, Clock clock) {
        this.queries = queries;
        this.periods = periods;
        this.inventoryReport = inventoryReport;
        this.batches = batches;
        this.sellability = sellability;
        this.inventoryProperties = inventoryProperties;
        this.properties = properties;
        this.readOnly = new TransactionTemplate(transactions.getTransactionManager());
        this.readOnly.setReadOnly(true);
        this.clock = clock;
        this.cache = Caffeine.newBuilder().maximumSize(100).expireAfterWrite(properties.dashboardCacheTtl()).build();
    }

    @Override
    @PreAuthorize(Role.HAS_ADMIN)
    public DashboardResponse dashboard(RangePreset range, LocalDate from, LocalDate to) {
        ReportPeriod period = periods.resolve(range, from, to);
        return cache.get(period, key -> readOnly.execute(status -> build(key)));
    }

    private DashboardResponse build(ReportPeriod period) {
        DashboardQueries.Sales sales = queries.sales(period);
        long refunds = queries.completedRefunds(period);
        DashboardQueries.Conversion conversion = queries.conversion(period);
        LocalDate today = sellability.today();
        long lowStock = inventoryReport.count(null, true, sellability.cutoffDate(),
                inventoryProperties.defaultLowStockThreshold());
        long nearExpiry = batches.findNearExpiry(today.plusDays(inventoryProperties.nearExpiryDays()),
                PageRequest.of(0, 1)).getTotalElements();
        return new DashboardResponse(period.from(), period.to(), period.zone().getId(), Instant.now(clock),
                usd(sales.revenueCents()), usd(refunds), usd(sales.revenueCents() - refunds), sales.orders(),
                sales.orders() == 0 ? null : usd(Math.floorDiv(sales.revenueCents() + sales.orders() / 2, sales.orders())),
                queries.newCustomers(period),
                new DashboardResponse.Conversion(conversion.placed(), conversion.paid(),
                        percent(conversion.paid(), conversion.placed())),
                queries.topProducts(period, properties.topProducts()).stream()
                        .map(p -> new DashboardResponse.TopProduct(p.productId(), p.productName(), p.units(),
                                usd(p.revenueCents())))
                        .toList(),
                breakdown(queries.ordersByStatus(period)),
                breakdown(queries.ordersByState(period)),
                new DashboardResponse.Stock(lowStock, nearExpiry, inventoryProperties.nearExpiryDays()),
                queries.openIssues());
    }

    private static List<DashboardResponse.Breakdown> breakdown(List<DashboardQueries.Count> counts) {
        return counts.stream().map(c -> new DashboardResponse.Breakdown(c.label(), c.orders(), usd(c.amountCents())))
                .toList();
    }

    private static MoneyResponse usd(long cents) {
        return MoneyResponse.of(Money.ofMinor(cents, Currencies.SELLING));
    }
}
