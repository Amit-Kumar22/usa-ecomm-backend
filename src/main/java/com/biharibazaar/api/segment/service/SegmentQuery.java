package com.biharibazaar.api.segment.service;

import com.biharibazaar.api.segment.domain.SegmentRules;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Turns segment rules into SQL. Every value is a bind parameter; only fixed SQL text is concatenated.
 */
final class SegmentQuery {

    static final String PAID = "('PAID', 'PARTIALLY_REFUNDED')";

    private static final String BASE = """
            FROM users u
            JOIN user_roles ur ON ur.user_id = u.id AND ur.role_code = 'CUSTOMER'
            LEFT JOIN (SELECT user_id, COUNT(*) AS orders, SUM(total_minor) AS spend, MAX(created_at) AS last_order_at
                       FROM orders WHERE payment_status IN """ + " " + PAID + " " + """
                       GROUP BY user_id) s ON s.user_id = u.id
            WHERE u.status = 'ACTIVE' AND u.deleted_at IS NULL""";

    static final String COLUMNS = """
            SELECT u.id, u.public_id, u.email, u.full_name, u.marketing_opt_in, u.created_at,
                   COALESCE(s.orders, 0) AS orders, COALESCE(s.spend, 0) AS spend, s.last_order_at """;

    final String where;
    final List<Object> args;

    private SegmentQuery(String where, List<Object> args) {
        this.where = where;
        this.args = args;
    }

    static SegmentQuery of(SegmentRules r, Instant now) {
        StringBuilder sql = new StringBuilder(BASE);
        List<Object> args = new ArrayList<>();
        if (r.minOrders() != null) {
            sql.append(" AND COALESCE(s.orders, 0) >= ?");
            args.add(r.minOrders());
        }
        if (r.maxOrders() != null) {
            sql.append(" AND COALESCE(s.orders, 0) <= ?");
            args.add(r.maxOrders());
        }
        if (r.minSpendMinor() != null) {
            sql.append(" AND COALESCE(s.spend, 0) >= ?");
            args.add(r.minSpendMinor());
        }
        if (r.maxSpendMinor() != null) {
            sql.append(" AND COALESCE(s.spend, 0) <= ?");
            args.add(r.maxSpendMinor());
        }
        if (r.orderedWithinDays() != null) {
            sql.append(" AND s.last_order_at >= ?");
            args.add(java.sql.Timestamp.from(now.minus(r.orderedWithinDays(), ChronoUnit.DAYS)));
        }
        if (r.notOrderedForDays() != null) {
            sql.append(" AND (s.last_order_at IS NULL OR s.last_order_at < ?)");
            args.add(java.sql.Timestamp.from(now.minus(r.notOrderedForDays(), ChronoUnit.DAYS)));
        }
        if (r.joinedWithinDays() != null) {
            sql.append(" AND u.created_at >= ?");
            args.add(java.sql.Timestamp.from(now.minus(r.joinedWithinDays(), ChronoUnit.DAYS)));
        }
        if (r.states() != null && !r.states().isEmpty()) {
            sql.append(" AND EXISTS (SELECT 1 FROM orders so WHERE so.user_id = u.id AND so.payment_status IN ")
                    .append(PAID).append(" AND so.ship_state_code IN (")
                    .append(String.join(",", r.states().stream().map(s -> "?").toList())).append("))");
            args.addAll(r.states());
        }
        if (r.marketingOptIn() != null) {
            sql.append(" AND u.marketing_opt_in = ?");
            args.add(r.marketingOptIn());
        }
        return new SegmentQuery(sql.toString(), args);
    }

    String count() {
        return "SELECT COUNT(*) " + where;
    }

    String page(int limit, long offset) {
        return COLUMNS + " " + where + " ORDER BY u.id LIMIT " + limit + " OFFSET " + offset;
    }

    String member() {
        return "SELECT COUNT(*) " + where + " AND u.id = ?";
    }
}
