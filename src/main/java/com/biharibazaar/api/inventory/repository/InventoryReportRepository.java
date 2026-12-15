package com.biharibazaar.api.inventory.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.time.LocalDate;
import java.util.List;

/**
 * Aggregated stock per SKU for dashboards, alerts and CSV export, computed in one SQL query over
 * live variants and batches in active warehouses.
 */
@Repository
@RequiredArgsConstructor
public class InventoryReportRepository {

    private static final String SELLABLE = "b.status = 'ACTIVE' AND b.qc_status = 'PASSED' AND (b.expiry_date IS NULL OR b.expiry_date >= :cutoff)";

    private static final String BASE = """
            FROM product_variants v
            JOIN products p ON p.id = v.product_id
            LEFT JOIN (stock_batches b JOIN warehouses w ON w.id = b.warehouse_id AND w.active = TRUE)
                   ON b.variant_id = v.id
            LEFT JOIN variant_inventory_settings s ON s.variant_id = v.id
            WHERE v.deleted_at IS NULL AND p.deleted_at IS NULL
            """;

    private static final String SELECT = """
            SELECT v.id AS variant_id, v.public_id AS variant_public_id, v.sku, v.name AS variant_name,
                   p.name AS product_name,
                   COALESCE(SUM(b.qty_available), 0) AS on_hand,
                   COALESCE(SUM(b.qty_reserved), 0) AS reserved,
                   COALESCE(SUM(b.qty_damaged), 0) AS damaged,
                   COALESCE(SUM(CASE WHEN %1$s THEN b.qty_available - b.qty_reserved ELSE 0 END), 0) AS sellable,
                   MIN(CASE WHEN %1$s AND b.qty_available > b.qty_reserved THEN b.expiry_date END) AS next_expiry,
                   COALESCE(s.low_stock_threshold, :defaultThreshold) AS threshold
            """.formatted(SELLABLE);

    private static final String GROUP = " GROUP BY v.id, v.public_id, v.sku, v.name, p.name, s.low_stock_threshold";

    private final NamedParameterJdbcTemplate jdbc;

    public List<StockRow> stock(String skuOrName, boolean lowStockOnly, LocalDate cutoff, int defaultThreshold,
                                int limit, long offset) {
        MapSqlParameterSource params = params(skuOrName, cutoff, defaultThreshold).addValue("limit", limit)
                .addValue("offset", offset);
        String sql = SELECT + BASE + filter(skuOrName) + GROUP + having(lowStockOnly)
                + " ORDER BY v.sku LIMIT :limit OFFSET :offset";
        return jdbc.query(sql, params, (rs, i) -> new StockRow(rs.getLong("variant_id"), rs.getString("variant_public_id"),
                rs.getString("sku"), rs.getString("product_name"), rs.getString("variant_name"), rs.getLong("on_hand"),
                rs.getLong("reserved"), rs.getLong("damaged"), rs.getLong("sellable"), rs.getInt("threshold"),
                toLocalDate(rs.getDate("next_expiry"))));
    }

    public long count(String skuOrName, boolean lowStockOnly, LocalDate cutoff, int defaultThreshold) {
        String inner = SELECT + BASE + filter(skuOrName) + GROUP + having(lowStockOnly);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM (" + inner + ") t",
                params(skuOrName, cutoff, defaultThreshold), Long.class);
        return total == null ? 0 : total;
    }

    private static MapSqlParameterSource params(String skuOrName, LocalDate cutoff, int defaultThreshold) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("cutoff", Date.valueOf(cutoff))
                .addValue("defaultThreshold", defaultThreshold);
        if (skuOrName != null && !skuOrName.isBlank()) {
            String like = "%" + skuOrName.strip().toLowerCase(java.util.Locale.ROOT)
                    .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            params.addValue("q", like);
        }
        return params;
    }

    private static String filter(String skuOrName) {
        return skuOrName == null || skuOrName.isBlank() ? "" : " AND (LOWER(v.sku) LIKE :q OR LOWER(p.name) LIKE :q)";
    }

    private static String having(boolean lowStockOnly) {
        return lowStockOnly ? " HAVING sellable <= threshold" : "";
    }

    private static LocalDate toLocalDate(Date date) {
        return date == null ? null : date.toLocalDate();
    }

    public record StockRow(long variantId, String variantPublicId, String sku, String productName, String variantName,
                           long onHand, long reserved, long damaged, long sellable, int lowStockThreshold,
                           LocalDate nextExpiry) {
    }
}
