package com.biharibazaar.api.report.repository;

import com.biharibazaar.api.report.domain.ReportPeriod;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

/**
 * Read-only SQL behind the reports. Each query returns at most {@code limit} rows; callers ask for one more
 * than they allow to detect a range that is too big.
 */
@Repository
@RequiredArgsConstructor
public class ReportQueries {

    private static final String PAID_IN_PERIOD = "o.paid_at >= :start AND o.paid_at < :end";

    private final NamedParameterJdbcTemplate jdbc;

    public List<SalesRow> sales(ReportPeriod period, int limit) {
        String sql = """
                SELECT o.order_number, o.paid_at, o.status, o.payment_status, o.ship_state_code, o.coupon_code,
                       o.items_subtotal_minor, o.item_discount_minor,
                       o.coupon_discount_minor + o.combo_discount_minor AS coupon_discount_minor, o.shipping_fee_minor,
                       o.packaging_fee_minor, o.import_duties_minor, o.customs_fees_minor, o.sales_tax_minor,
                       o.total_minor,
                       (SELECT COALESCE(SUM(r.amount_minor), 0) FROM refunds r
                         WHERE r.order_id = o.id AND r.status = 'COMPLETED') AS refunded_minor
                FROM orders o
                WHERE %s
                ORDER BY o.paid_at, o.id
                LIMIT :limit""".formatted(PAID_IN_PERIOD);
        return jdbc.query(sql, params(period, limit), (rs, i) -> new SalesRow(rs.getString("order_number"),
                instant(rs, "paid_at"), rs.getString("status"), rs.getString("payment_status"),
                rs.getString("ship_state_code"), rs.getString("coupon_code"), rs.getLong("items_subtotal_minor"),
                rs.getLong("item_discount_minor"), rs.getLong("coupon_discount_minor"), rs.getLong("shipping_fee_minor"),
                rs.getLong("packaging_fee_minor"), rs.getLong("import_duties_minor"), rs.getLong("customs_fees_minor"),
                rs.getLong("sales_tax_minor"), rs.getLong("total_minor"), rs.getLong("refunded_minor")));
    }

    public List<ProductSalesRow> productSales(ReportPeriod period, int limit) {
        String sql = """
                SELECT oi.sku, MIN(oi.product_name) AS product_name, MIN(oi.variant_name) AS variant_name,
                       COUNT(DISTINCT oi.order_id) AS orders, SUM(oi.quantity) AS units,
                       SUM(oi.unit_price_minor * oi.quantity) AS gross_minor,
                       SUM(oi.coupon_discount_minor + oi.combo_discount_minor) AS coupon_minor, SUM(oi.net_amount_minor) AS net_minor
                FROM orders o JOIN order_items oi ON oi.order_id = o.id
                WHERE %s
                GROUP BY oi.sku
                ORDER BY net_minor DESC, oi.sku
                LIMIT :limit""".formatted(PAID_IN_PERIOD);
        return jdbc.query(sql, params(period, limit), (rs, i) -> new ProductSalesRow(rs.getString("sku"),
                rs.getString("product_name"), rs.getString("variant_name"), rs.getLong("orders"), rs.getLong("units"),
                rs.getLong("gross_minor"), rs.getLong("coupon_minor"), rs.getLong("net_minor")));
    }

    public List<ValuationRow> inventoryValuation(int limit) {
        String sql = """
                SELECT w.code AS warehouse, v.sku, p.name AS product_name, v.name AS variant_name,
                       COUNT(*) AS batches, SUM(b.qty_available) AS units, SUM(b.qty_reserved) AS reserved,
                       SUM(CASE WHEN b.qc_status = 'PENDING' THEN b.qty_available ELSE 0 END) AS qc_pending,
                       SUM(b.qty_available * b.unit_cost_minor) AS value_paise, MIN(b.expiry_date) AS next_expiry
                FROM stock_batches b
                JOIN warehouses w ON w.id = b.warehouse_id
                JOIN product_variants v ON v.id = b.variant_id
                JOIN products p ON p.id = v.product_id
                WHERE b.status = 'ACTIVE' AND b.qc_status <> 'FAILED' AND b.qty_available > 0
                GROUP BY w.code, v.sku, p.name, v.name
                ORDER BY w.code, v.sku
                LIMIT :limit""";
        return jdbc.query(sql, new MapSqlParameterSource("limit", limit), (rs, i) -> new ValuationRow(
                rs.getString("warehouse"), rs.getString("sku"), rs.getString("product_name"), rs.getString("variant_name"),
                rs.getLong("batches"), rs.getLong("units"), rs.getLong("reserved"), rs.getLong("qc_pending"),
                rs.getLong("value_paise"), rs.getObject("next_expiry", LocalDate.class)));
    }

    /**
     * One row per order and variant, with the purchase cost of the batches allocated to it.
     */
    public List<MarginRow> margin(ReportPeriod period, int limit) {
        String sql = """
                SELECT t.paid_at, t.sku, t.product_name, t.variant_name, t.units, t.revenue_minor,
                       COALESCE(c.cost_paise, 0) AS cost_paise, COALESCE(c.units, 0) AS costed_units
                FROM (SELECT o.order_number, o.paid_at, oi.variant_id, MIN(oi.sku) AS sku,
                             MIN(oi.product_name) AS product_name, MIN(oi.variant_name) AS variant_name,
                             SUM(oi.quantity) AS units, SUM(oi.net_amount_minor) AS revenue_minor
                      FROM orders o JOIN order_items oi ON oi.order_id = o.id
                      WHERE %1$s AND o.payment_status <> 'REFUNDED'
                      GROUP BY o.id, o.order_number, o.paid_at, oi.variant_id) t
                LEFT JOIN (SELECT r.order_reference, r.variant_id, SUM(r.quantity * b.unit_cost_minor) AS cost_paise,
                                  SUM(r.quantity) AS units
                           FROM inventory_reservations r JOIN stock_batches b ON b.id = r.batch_id
                           WHERE r.status IN ('CONFIRMED', 'CONSUMED')
                             AND r.order_reference IN (SELECT o.order_number FROM orders o WHERE %1$s)
                           GROUP BY r.order_reference, r.variant_id) c
                       ON c.order_reference = t.order_number AND c.variant_id = t.variant_id
                ORDER BY t.paid_at, t.order_number, t.sku
                LIMIT :limit""".formatted(PAID_IN_PERIOD);
        return jdbc.query(sql, params(period, limit), (rs, i) -> new MarginRow(instant(rs, "paid_at"),
                rs.getString("sku"), rs.getString("product_name"), rs.getString("variant_name"), rs.getLong("units"),
                rs.getLong("revenue_minor"), rs.getLong("cost_paise"), rs.getLong("costed_units")));
    }

    public List<CouponRow> couponUsage(ReportPeriod period, int limit) {
        String sql = """
                SELECT c.code, c.type, COUNT(*) AS uses, COUNT(DISTINCT cr.user_id) AS customers,
                       SUM(cr.discount_minor) AS discount_minor, SUM(o.total_minor) AS order_total_minor
                FROM coupon_redemptions cr
                JOIN coupons c ON c.id = cr.coupon_id
                JOIN orders o ON o.id = cr.order_id
                WHERE cr.released_at IS NULL AND %s
                GROUP BY c.id, c.code, c.type
                ORDER BY uses DESC, c.code
                LIMIT :limit""".formatted(PAID_IN_PERIOD);
        return jdbc.query(sql, params(period, limit), (rs, i) -> new CouponRow(rs.getString("code"), rs.getString("type"),
                rs.getLong("uses"), rs.getLong("customers"), rs.getLong("discount_minor"), rs.getLong("order_total_minor")));
    }

    public List<ShippingCostRow> shippingCost(ReportPeriod period, int limit) {
        String sql = """
                SELECT o.order_number, s.public_id, s.kind, s.carrier, s.tracking_number, s.shipped_at, o.service_level,
                       o.ship_state_code, s.gross_weight_g,
                       CASE WHEN s.kind = 'ORIGINAL' THEN o.shipping_fee_minor ELSE 0 END AS charged_minor,
                       s.shipping_cost_minor, s.shipping_cost_currency
                FROM shipments s JOIN orders o ON o.id = s.order_id
                WHERE s.shipped_at >= :start AND s.shipped_at < :end
                ORDER BY s.shipped_at, s.id
                LIMIT :limit""";
        return jdbc.query(sql, params(period, limit), (rs, i) -> new ShippingCostRow(rs.getString("order_number"),
                rs.getString("public_id"), rs.getString("kind"), rs.getString("carrier"), rs.getString("tracking_number"),
                instant(rs, "shipped_at"), rs.getString("service_level"), rs.getString("ship_state_code"),
                rs.getObject("gross_weight_g", Integer.class), rs.getLong("charged_minor"),
                rs.getObject("shipping_cost_minor", Long.class), rs.getString("shipping_cost_currency")));
    }

    public List<RefundRow> refunds(ReportPeriod period, int limit) {
        String sql = """
                SELECT r.public_id, o.order_number, r.created_at, r.amount_minor, r.currency, r.status, r.reason,
                       r.paypal_refund_id, r.failure_reason, r.requested_by
                FROM refunds r JOIN orders o ON o.id = r.order_id
                WHERE r.created_at >= :start AND r.created_at < :end
                ORDER BY r.created_at, r.id
                LIMIT :limit""";
        return jdbc.query(sql, params(period, limit), (rs, i) -> new RefundRow(rs.getString("public_id"),
                rs.getString("order_number"), instant(rs, "created_at"), rs.getLong("amount_minor"), rs.getString("currency"),
                rs.getString("status"), rs.getString("reason"), rs.getString("paypal_refund_id"),
                rs.getString("failure_reason"), rs.getString("requested_by")));
    }

    /**
     * One row per shipped line, with the latest commercial invoice of its shipment.
     */
    public List<ExportLineRow> exportLines(ReportPeriod period, int limit) {
        String sql = """
                SELECT s.public_id AS shipment_id, s.kind, s.shipped_at, o.order_number, o.ship_country_code,
                       o.ship_state_code, d.document_number, d.created_at AS invoice_date, oi.sku, oi.product_name,
                       oi.variant_name, oi.hs_code, si.quantity AS shipped_qty, oi.quantity AS ordered_qty,
                       oi.net_amount_minor, oi.unit_price_minor
                FROM shipments s
                JOIN orders o ON o.id = s.order_id
                JOIN shipment_items si ON si.shipment_id = s.id
                JOIN order_items oi ON oi.id = si.order_item_id
                LEFT JOIN order_documents d ON d.id = (SELECT MAX(d2.id) FROM order_documents d2
                                                       WHERE d2.shipment_id = s.id AND d2.type = 'COMMERCIAL_INVOICE')
                WHERE s.shipped_at >= :start AND s.shipped_at < :end
                ORDER BY s.shipped_at, s.id, oi.id
                LIMIT :limit""";
        return jdbc.query(sql, params(period, limit), (rs, i) -> new ExportLineRow(rs.getString("shipment_id"),
                rs.getString("kind"), instant(rs, "shipped_at"), rs.getString("order_number"),
                rs.getString("ship_country_code"), rs.getString("ship_state_code"), rs.getString("document_number"),
                instant(rs, "invoice_date"), rs.getString("sku"), rs.getString("product_name"),
                rs.getString("variant_name"), rs.getString("hs_code"), rs.getInt("shipped_qty"), rs.getInt("ordered_qty"),
                declaredValue(rs.getLong("net_amount_minor"), rs.getLong("unit_price_minor"), rs.getInt("ordered_qty"),
                        rs.getInt("shipped_qty"))));
    }

    /**
     * The parcel's share of the line as the commercial invoice declares it (see {@code CustomsLine}): free goods
     * keep their price, and leftover cents go to the first units.
     */
    static long declaredValue(long netAmount, long unitPrice, int orderedQty, int shippedQty) {
        long total = netAmount > 0 ? netAmount : Math.multiplyExact(unitPrice, (long) orderedQty);
        long unit = total / orderedQty;
        return unit * shippedQty + Math.min(shippedQty, total % orderedQty);
    }

    private static MapSqlParameterSource params(ReportPeriod period, int limit) {
        return new MapSqlParameterSource().addValue("start", period.startUtc()).addValue("end", period.endUtc())
                .addValue("limit", limit);
    }

    static Instant instant(ResultSet rs, String column) throws SQLException {
        LocalDateTime value = rs.getObject(column, LocalDateTime.class);
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }

    public record SalesRow(String orderNumber, Instant paidAt, String status, String paymentStatus, String state,
                           String couponCode, long itemsSubtotal, long itemDiscount, long couponDiscount, long shipping,
                           long packaging, long importDuties, long customsFees, long salesTax, long total, long refunded) {
    }

    public record ProductSalesRow(String sku, String productName, String variantName, long orders, long units,
                                  long gross, long couponDiscount, long net) {
    }

    public record ValuationRow(String warehouse, String sku, String productName, String variantName, long batches,
                               long units, long reserved, long qcPending, long valuePaise, LocalDate nextExpiry) {
    }

    public record MarginRow(Instant paidAt, String sku, String productName, String variantName, long units,
                            long revenueCents, long costPaise, long costedUnits) {
    }

    public record CouponRow(String code, String type, long uses, long customers, long discount, long orderTotal) {
    }

    public record ShippingCostRow(String orderNumber, String shipmentId, String kind, String carrier,
                                  String trackingNumber, Instant shippedAt, String serviceLevel, String state,
                                  Integer grossWeightG, long charged, Long cost, String costCurrency) {
    }

    public record RefundRow(String refundId, String orderNumber, Instant createdAt, long amount, String currency,
                            String status, String reason, String paypalRefundId, String failureReason,
                            String requestedBy) {
    }

    public record ExportLineRow(String shipmentId, String kind, Instant shippedAt, String orderNumber, String country,
                                String state, String invoiceNumber, Instant invoiceDate, String sku, String productName,
                                String variantName, String hsCode, int shippedQty, int orderedQty, long declaredValue) {
    }
}
