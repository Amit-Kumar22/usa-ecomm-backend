package com.biharibazaar.api.report.repository;

import com.biharibazaar.api.report.domain.ReportPeriod;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Aggregates for the admin dashboard. Each query is one indexed scan of the period.
 */
@Repository
@RequiredArgsConstructor
public class DashboardQueries {

    private final NamedParameterJdbcTemplate jdbc;

    public Sales sales(ReportPeriod period) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) AS orders, COALESCE(SUM(o.total_minor), 0) AS revenue
                FROM orders o WHERE o.paid_at >= :start AND o.paid_at < :end""", params(period),
                (rs, i) -> new Sales(rs.getLong("orders"), rs.getLong("revenue")));
    }

    public long completedRefunds(ReportPeriod period) {
        Long sum = jdbc.queryForObject("""
                SELECT COALESCE(SUM(r.amount_minor), 0) FROM refunds r
                WHERE r.status = 'COMPLETED' AND r.created_at >= :start AND r.created_at < :end""", params(period),
                Long.class);
        return sum == null ? 0 : sum;
    }

    public long newCustomers(ReportPeriod period) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM users u
                WHERE u.created_at >= :start AND u.created_at < :end AND u.status <> 'DELETED'
                  AND EXISTS (SELECT 1 FROM user_roles r WHERE r.user_id = u.id AND r.role_code = 'CUSTOMER')""",
                params(period), Long.class);
        return count == null ? 0 : count;
    }

    /**
     * Orders placed in the period, and how many of them have been paid.
     */
    public Conversion conversion(ReportPeriod period) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) AS placed, COALESCE(SUM(CASE WHEN o.paid_at IS NOT NULL THEN 1 ELSE 0 END), 0) AS paid
                FROM orders o WHERE o.created_at >= :start AND o.created_at < :end""", params(period),
                (rs, i) -> new Conversion(rs.getLong("placed"), rs.getLong("paid")));
    }

    public List<TopProduct> topProducts(ReportPeriod period, int limit) {
        return jdbc.query("""
                SELECT oi.product_public_id, MIN(oi.product_name) AS product_name, SUM(oi.quantity) AS units,
                       SUM(oi.net_amount_minor) AS revenue
                FROM orders o JOIN order_items oi ON oi.order_id = o.id
                WHERE o.paid_at >= :start AND o.paid_at < :end
                GROUP BY oi.product_public_id
                ORDER BY revenue DESC, units DESC, product_name
                LIMIT :limit""", params(period).addValue("limit", limit),
                (rs, i) -> new TopProduct(rs.getString("product_public_id"), rs.getString("product_name"),
                        rs.getLong("units"), rs.getLong("revenue")));
    }

    public List<Count> ordersByStatus(ReportPeriod period) {
        return jdbc.query("""
                SELECT o.status AS label, COUNT(*) AS orders, COALESCE(SUM(o.total_minor), 0) AS amount
                FROM orders o WHERE o.created_at >= :start AND o.created_at < :end
                GROUP BY o.status ORDER BY orders DESC, o.status""", params(period),
                (rs, i) -> new Count(rs.getString("label"), rs.getLong("orders"), rs.getLong("amount")));
    }

    public List<Count> ordersByState(ReportPeriod period) {
        return jdbc.query("""
                SELECT o.ship_state_code AS label, COUNT(*) AS orders, COALESCE(SUM(o.total_minor), 0) AS amount
                FROM orders o WHERE o.paid_at >= :start AND o.paid_at < :end
                GROUP BY o.ship_state_code ORDER BY orders DESC, o.ship_state_code""", params(period),
                (rs, i) -> new Count(rs.getString("label"), rs.getLong("orders"), rs.getLong("amount")));
    }

    public long openIssues() {
        Long count = jdbc.getJdbcTemplate().queryForObject("SELECT COUNT(*) FROM order_issues WHERE status = 'OPEN'",
                Long.class);
        return count == null ? 0 : count;
    }

    private static MapSqlParameterSource params(ReportPeriod period) {
        return new MapSqlParameterSource().addValue("start", period.startUtc()).addValue("end", period.endUtc());
    }

    public record Sales(long orders, long revenueCents) {
    }

    public record Conversion(long placed, long paid) {
    }

    public record TopProduct(String productId, String productName, long units, long revenueCents) {
    }

    public record Count(String label, long orders, long amountCents) {
    }
}
