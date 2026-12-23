package com.biharibazaar.api.report.service;

import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.report.config.ReportProperties;
import com.biharibazaar.api.report.domain.ColumnType;
import com.biharibazaar.api.report.domain.RangePreset;
import com.biharibazaar.api.report.domain.ReportPeriod;
import com.biharibazaar.api.report.domain.ReportType;
import com.biharibazaar.api.report.dto.ReportInfoResponse;
import com.biharibazaar.api.report.dto.ReportTable;
import com.biharibazaar.api.report.export.CsvReportWriter;
import com.biharibazaar.api.report.export.ReportFormat;
import com.biharibazaar.api.report.export.XlsxReportWriter;
import com.biharibazaar.api.report.repository.ReportQueries;
import com.biharibazaar.api.security.Role;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.biharibazaar.api.report.service.ReportBuilder.money;
import static com.biharibazaar.api.report.service.ReportBuilder.percent;

@Slf4j
@Service
@RequiredArgsConstructor
@PreAuthorize(Role.HAS_ADMIN)
public class ReportServiceImpl implements ReportService {

    private static final String USD = " (USD)";
    private static final String INR = " (INR)";

    private final ReportQueries queries;
    private final ReportPeriods periods;
    private final ExchangeRateService exchangeRates;
    private final ReportProperties properties;
    private final CsvReportWriter csv;
    private final XlsxReportWriter xlsx;
    private final Clock clock;

    @Override
    public List<ReportInfoResponse> list() {
        return Arrays.stream(ReportType.values())
                .map(type -> new ReportInfoResponse(type.slug(), type.title(), type.description(), type.usesPeriod()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ReportTable generate(ReportType type, RangePreset range, LocalDate from, LocalDate to) {
        ReportPeriod period = periods.resolve(range, from, to);
        ReportBuilder builder = switch (type) {
            case SALES -> sales(period);
            case PRODUCT_SALES -> productSales(period);
            case INVENTORY_VALUATION -> inventoryValuation();
            case GROSS_MARGIN -> grossMargin(period);
            case COUPON_USAGE -> couponUsage(period);
            case SHIPPING_COST -> shippingCost(period);
            case REFUNDS -> refunds(period);
            case GST_EXPORT -> gstExport(period);
        };
        return builder.build(period, Instant.now(clock));
    }

    @Override
    @Transactional(readOnly = true)
    public ExportedReport export(ReportType type, RangePreset range, LocalDate from, LocalDate to, ReportFormat format) {
        ReportTable table = generate(type, range, from, to);
        byte[] content = format == ReportFormat.CSV ? csv.write(table) : xlsx.write(table);
        String name = table.from() == null ? type.slug() + "-" + LocalDate.ofInstant(table.generatedAt(),
                properties.timeZone()) : type.slug() + "-" + table.from() + "_" + table.to();
        log.info("Report {} exported as {} ({} rows)", type.slug(), format, table.rows().size());
        return new ExportedReport(name + "." + format.extension(), format, content);
    }

    private ReportBuilder sales(ReportPeriod period) {
        ReportBuilder report = new ReportBuilder(ReportType.SALES)
                .column("orderNumber", "Order", ColumnType.TEXT)
                .column("paidAt", "Paid at", ColumnType.DATETIME)
                .column("status", "Status", ColumnType.TEXT)
                .column("paymentStatus", "Payment", ColumnType.TEXT)
                .column("state", "State", ColumnType.TEXT)
                .column("coupon", "Coupon", ColumnType.TEXT)
                .summed("itemsSubtotal", "Items at regular price" + USD, ColumnType.MONEY)
                .summed("itemDiscount", "Sale discount" + USD, ColumnType.MONEY)
                .summed("couponDiscount", "Coupon and combo discount" + USD, ColumnType.MONEY)
                .summed("shipping", "Shipping" + USD, ColumnType.MONEY)
                .summed("packaging", "Packaging" + USD, ColumnType.MONEY)
                .summed("importDuties", "Import duties" + USD, ColumnType.MONEY)
                .summed("customsFees", "Customs fees" + USD, ColumnType.MONEY)
                .summed("salesTax", "Sales tax" + USD, ColumnType.MONEY)
                .summed("total", "Order total" + USD, ColumnType.MONEY)
                .summed("refunded", "Refunded" + USD, ColumnType.MONEY)
                .summed("net", "Net after refunds" + USD, ColumnType.MONEY)
                .note("Orders are counted on the day they were paid. Refunds are those completed so far.");
        for (ReportQueries.SalesRow r : limited(queries.sales(period, limit()))) {
            report.row(r.orderNumber(), r.paidAt(), r.status(), r.paymentStatus(), r.state(), r.couponCode(),
                    money(r.itemsSubtotal()), money(r.itemDiscount()), money(r.couponDiscount()), money(r.shipping()),
                    money(r.packaging()), money(r.importDuties()), money(r.customsFees()), money(r.salesTax()),
                    money(r.total()), money(r.refunded()), money(r.total() - r.refunded()));
        }
        return report;
    }

    private ReportBuilder productSales(ReportPeriod period) {
        ReportBuilder report = new ReportBuilder(ReportType.PRODUCT_SALES)
                .column("sku", "SKU", ColumnType.TEXT)
                .column("product", "Product", ColumnType.TEXT)
                .column("variant", "Variant", ColumnType.TEXT)
                .summed("orders", "Orders", ColumnType.INTEGER)
                .summed("units", "Units", ColumnType.INTEGER)
                .summed("gross", "Sales at selling price" + USD, ColumnType.MONEY)
                .summed("couponDiscount", "Coupon and combo discount" + USD, ColumnType.MONEY)
                .summed("net", "Net sales" + USD, ColumnType.MONEY)
                .note("Goods only: shipping, duties and tax are in the sales report.");
        for (ReportQueries.ProductSalesRow r : limited(queries.productSales(period, limit()))) {
            report.row(r.sku(), r.productName(), r.variantName(), r.orders(), r.units(), money(r.gross()),
                    money(r.couponDiscount()), money(r.net()));
        }
        return report;
    }

    private ReportBuilder inventoryValuation() {
        ReportBuilder report = new ReportBuilder(ReportType.INVENTORY_VALUATION)
                .column("warehouse", "Warehouse", ColumnType.TEXT)
                .column("sku", "SKU", ColumnType.TEXT)
                .column("product", "Product", ColumnType.TEXT)
                .column("variant", "Variant", ColumnType.TEXT)
                .summed("batches", "Batches", ColumnType.INTEGER)
                .summed("units", "Units on hand", ColumnType.INTEGER)
                .summed("reserved", "Reserved for orders", ColumnType.INTEGER)
                .summed("qcPending", "Awaiting QC", ColumnType.INTEGER)
                .column("averageCost", "Average unit cost" + INR, ColumnType.MONEY)
                .summed("value", "Value at cost" + INR, ColumnType.MONEY)
                .column("nextExpiry", "Earliest expiry", ColumnType.DATE)
                .note("Active batches that did not fail QC. Damaged and expired stock is left out.");
        for (ReportQueries.ValuationRow r : limited(queries.inventoryValuation(limit()))) {
            BigDecimal average = r.units() == 0 ? null : BigDecimal.valueOf(r.valuePaise())
                    .divide(BigDecimal.valueOf(r.units() * 100L), 2, RoundingMode.HALF_UP);
            report.row(r.warehouse(), r.sku(), r.productName(), r.variantName(), r.batches(), r.units(), r.reserved(),
                    r.qcPending(), average, money(r.valuePaise()), r.nextExpiry());
        }
        return report;
    }

    private ReportBuilder grossMargin(ReportPeriod period) {
        ReportBuilder report = new ReportBuilder(ReportType.GROSS_MARGIN)
                .column("sku", "SKU", ColumnType.TEXT)
                .column("product", "Product", ColumnType.TEXT)
                .column("variant", "Variant", ColumnType.TEXT)
                .summed("units", "Units", ColumnType.INTEGER)
                .summed("revenue", "Net sales" + USD, ColumnType.MONEY)
                .summed("costInr", "Purchase cost" + INR, ColumnType.MONEY)
                .summed("costUsd", "Purchase cost" + USD, ColumnType.MONEY)
                .summed("margin", "Gross margin" + USD, ColumnType.MONEY)
                .column("marginPercent", "Gross margin %", ColumnType.PERCENT)
                .column("costComplete", "Cost known for all units", ColumnType.TEXT)
                .note("Cost is what the batches allocated to each order cost us, converted at the admin USD/INR rate "
                        + "in force on the payment day. Internal figures, not for tax.")
                .note("Fully refunded orders are left out; partial refunds are not deducted.");
        ExchangeRates rates = exchangeRates.all();
        Map<String, MarginTotals> bySku = new LinkedHashMap<>();
        for (ReportQueries.MarginRow r : limited(queries.margin(period, limit()))) {
            MarginTotals totals = bySku.computeIfAbsent(r.sku(), sku -> new MarginTotals(r.productName(), r.variantName()));
            totals.units += r.units();
            totals.revenue += r.revenueCents();
            totals.costPaise += r.costPaise();
            totals.costCents += rates.inrToUsdMinor(r.costPaise(), period.localDate(r.paidAt()));
            totals.complete &= r.costedUnits() >= r.units();
        }
        bySku.entrySet().stream()
                .sorted(Map.Entry.comparingByValue((a, b) -> Long.compare(b.revenue, a.revenue)))
                .forEach(entry -> {
                    MarginTotals t = entry.getValue();
                    long margin = t.revenue - t.costCents;
                    report.row(entry.getKey(), t.product, t.variant, t.units, money(t.revenue), money(t.costPaise),
                            money(t.costCents), money(margin), percent(margin, t.revenue), t.complete ? "Yes" : "No");
                });
        return report;
    }

    private ReportBuilder couponUsage(ReportPeriod period) {
        ReportBuilder report = new ReportBuilder(ReportType.COUPON_USAGE)
                .column("code", "Coupon", ColumnType.TEXT)
                .column("type", "Type", ColumnType.TEXT)
                .summed("uses", "Uses", ColumnType.INTEGER)
                .summed("customers", "Customers", ColumnType.INTEGER)
                .summed("discount", "Discount given" + USD, ColumnType.MONEY)
                .summed("orderTotal", "Order totals" + USD, ColumnType.MONEY)
                .note("Orders paid in the period. Coupons released by an unpaid or cancelled order are left out.");
        for (ReportQueries.CouponRow r : limited(queries.couponUsage(period, limit()))) {
            report.row(r.code(), r.type(), r.uses(), r.customers(), money(r.discount()), money(r.orderTotal()));
        }
        return report;
    }

    private ReportBuilder shippingCost(ReportPeriod period) {
        ReportBuilder report = new ReportBuilder(ReportType.SHIPPING_COST)
                .column("orderNumber", "Order", ColumnType.TEXT)
                .column("shipmentId", "Shipment", ColumnType.TEXT)
                .column("kind", "Parcel", ColumnType.TEXT)
                .column("carrier", "Carrier", ColumnType.TEXT)
                .column("trackingNumber", "Tracking number", ColumnType.TEXT)
                .column("shippedAt", "Handed over", ColumnType.DATETIME)
                .column("serviceLevel", "Service", ColumnType.TEXT)
                .column("state", "State", ColumnType.TEXT)
                .column("grossWeightG", "Weight (g)", ColumnType.INTEGER)
                .summed("charged", "Charged to customer" + USD, ColumnType.MONEY)
                .column("cost", "Courier bill", ColumnType.MONEY)
                .column("costCurrency", "Bill currency", ColumnType.TEXT)
                .summed("costUsd", "Courier bill" + USD, ColumnType.MONEY)
                .summed("difference", "Charged minus cost" + USD, ColumnType.MONEY)
                .note("Replacement parcels were not charged. Rows without a bill were not entered yet; they are left "
                        + "out of the bill and difference totals.")
                .note("Bills in INR are converted at the admin USD/INR rate on the handover day.");
        List<ReportQueries.ShippingCostRow> rows = limited(queries.shippingCost(period, limit()));
        ExchangeRates rates = rows.stream().anyMatch(r -> "INR".equals(r.costCurrency())) ? exchangeRates.all() : null;
        for (ReportQueries.ShippingCostRow r : rows) {
            Long costUsd = r.cost() == null ? null : "INR".equals(r.costCurrency())
                    ? rates.inrToUsdMinor(r.cost(), period.localDate(r.shippedAt())) : r.cost();
            report.row(r.orderNumber(), r.shipmentId(), r.kind(), r.carrier(), r.trackingNumber(), r.shippedAt(),
                    r.serviceLevel(), r.state(), r.grossWeightG(), money(r.charged()), money(r.cost()), r.costCurrency(),
                    money(costUsd), costUsd == null ? null : money(r.charged() - costUsd));
        }
        return report;
    }

    private ReportBuilder refunds(ReportPeriod period) {
        ReportBuilder report = new ReportBuilder(ReportType.REFUNDS)
                .column("refundId", "Refund", ColumnType.TEXT)
                .column("orderNumber", "Order", ColumnType.TEXT)
                .column("createdAt", "Requested at", ColumnType.DATETIME)
                .column("status", "Status", ColumnType.TEXT)
                .column("amount", "Amount", ColumnType.MONEY)
                .column("currency", "Currency", ColumnType.TEXT)
                .summed("completed", "Completed" + USD, ColumnType.MONEY)
                .column("reason", "Reason", ColumnType.TEXT)
                .column("paypalRefundId", "PayPal refund id", ColumnType.TEXT)
                .column("failureReason", "Failure", ColumnType.TEXT)
                .column("requestedBy", "Requested by", ColumnType.TEXT);
        for (ReportQueries.RefundRow r : limited(queries.refunds(period, limit()))) {
            report.row(r.refundId(), r.orderNumber(), r.createdAt(), r.status(), money(r.amount()), r.currency(),
                    "COMPLETED".equals(r.status()) ? money(r.amount()) : null, r.reason(), r.paypalRefundId(),
                    r.failureReason(), r.requestedBy());
        }
        return report;
    }

    private ReportBuilder gstExport(ReportPeriod period) {
        ReportBuilder report = new ReportBuilder(ReportType.GST_EXPORT)
                .column("invoiceNumber", "Commercial invoice", ColumnType.TEXT)
                .column("invoiceDate", "Invoice date", ColumnType.DATE)
                .column("shippedAt", "Shipped at", ColumnType.DATETIME)
                .column("orderNumber", "Order", ColumnType.TEXT)
                .column("parcel", "Parcel", ColumnType.TEXT)
                .column("destination", "Destination", ColumnType.TEXT)
                .column("hsCode", "HS code", ColumnType.TEXT)
                .column("description", "Description", ColumnType.TEXT)
                .column("sku", "SKU", ColumnType.TEXT)
                .summed("quantity", "Quantity", ColumnType.INTEGER)
                .summed("valueUsd", "Value" + USD, ColumnType.MONEY)
                .column("rate", "USD/INR rate", ColumnType.DECIMAL)
                .summed("valueInr", "Value" + INR, ColumnType.MONEY)
                .column("igstRate", "IGST %", ColumnType.PERCENT)
                .summed("igst", "IGST" + INR, ColumnType.MONEY)
                .column("supplyType", "Supply type", ColumnType.TEXT)
                .note("Values are as declared on the commercial invoice. INR uses the admin rate on the shipping day; "
                        + "the shipping bill's customs rate may differ and is the one to file with.")
                .note("A missing invoice number means the commercial invoice was not generated for that parcel.");
        List<ReportQueries.ExportLineRow> rows = limited(queries.exportLines(period, limit()));
        ExchangeRates rates = rows.isEmpty() ? null : exchangeRates.all();
        for (ReportQueries.ExportLineRow r : rows) {
            LocalDate day = period.localDate(r.shippedAt());
            BigDecimal rate = rates.on(day);
            BigDecimal usd = money(r.declaredValue());
            BigDecimal inr = usd.multiply(rate).setScale(2, RoundingMode.HALF_UP);
            report.row(r.invoiceNumber(), r.invoiceDate() == null ? null : period.localDate(r.invoiceDate()),
                    r.shippedAt(), r.orderNumber(), r.kind(), r.state() + ", " + r.country(), r.hsCode(),
                    r.productName() + " - " + r.variantName(), r.sku(), (long) r.shippedQty(), usd,
                    rate.stripTrailingZeros(), inr, BigDecimal.ZERO.setScale(2), BigDecimal.ZERO.setScale(2),
                    "Export under LUT without payment of IGST");
        }
        return report;
    }

    private int limit() {
        return properties.maxRows() + 1;
    }

    private <T> List<T> limited(List<T> rows) {
        if (rows.size() > properties.maxRows()) {
            throw new BusinessRuleException(ErrorCode.INVALID_REPORT_RANGE, "This report has more than "
                    + properties.maxRows() + " rows. Choose a shorter range.");
        }
        return rows;
    }

    private static final class MarginTotals {
        private final String product;
        private final String variant;
        private long units;
        private long revenue;
        private long costPaise;
        private long costCents;
        private boolean complete = true;

        private MarginTotals(String product, String variant) {
            this.product = product;
            this.variant = variant;
        }
    }
}
