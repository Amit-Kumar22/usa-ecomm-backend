package com.biharibazaar.api.order.repository;

import com.biharibazaar.api.catalog.service.PurchaseAffinitySource;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Co-purchases from paid orders of the last year.
 */
@Repository
@RequiredArgsConstructor
public class OrderAffinityQueries implements PurchaseAffinitySource {

    private final JdbcTemplate jdbc;

    @Override
    public List<Long> boughtWith(Long productId, int limit) {
        return jdbc.queryForList("""
                SELECT pv2.product_id
                FROM order_items oi1
                JOIN product_variants pv1 ON pv1.id = oi1.variant_id
                JOIN orders o ON o.id = oi1.order_id
                JOIN order_items oi2 ON oi2.order_id = oi1.order_id
                JOIN product_variants pv2 ON pv2.id = oi2.variant_id
                WHERE pv1.product_id = ? AND pv2.product_id <> pv1.product_id
                  AND o.paid_at IS NOT NULL AND o.paid_at >= NOW(6) - INTERVAL 365 DAY
                GROUP BY pv2.product_id
                ORDER BY COUNT(DISTINCT oi1.order_id) DESC, MAX(o.paid_at) DESC, pv2.product_id
                LIMIT ?""", Long.class, productId, limit);
    }
}
