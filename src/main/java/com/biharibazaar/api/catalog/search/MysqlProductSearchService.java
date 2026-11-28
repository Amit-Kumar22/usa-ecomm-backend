package com.biharibazaar.api.catalog.search;

import lombok.RequiredArgsConstructor;
import com.biharibazaar.api.inventory.service.SellabilityPolicy;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Product search on MySQL: FULLTEXT (boolean mode, prefix terms) over name, short description,
 * description and tags, ranked by relevance, combined with category, price, tag, veg, stock and
 * collection filters. The in-stock filter applies the inventory sellability rule (QC passed, active,
 * enough shelf life at delivery) to {@code stock_batches} inside the same SQL query so pagination is exact.
 */
@Service
@RequiredArgsConstructor
public class MysqlProductSearchService implements ProductSearchService {

    private static final String MATCH = "MATCH(p.name, p.short_description, p.description, p.search_tags) AGAINST (:q IN BOOLEAN MODE)";
    private static final String LIVE_VARIANT_PRICES = """
            JOIN (SELECT product_id, MIN(price_amount_minor) AS min_price
                  FROM product_variants WHERE active = TRUE AND deleted_at IS NULL GROUP BY product_id) pv
              ON pv.product_id = p.id
            """;

    private final NamedParameterJdbcTemplate jdbc;
    private final SellabilityPolicy sellabilityPolicy;

    @Override
    @Transactional(readOnly = true)
    public ProductSearchResult search(ProductSearchCriteria criteria, int page, int size) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        StringBuilder from = new StringBuilder("""
                FROM products p
                JOIN categories c ON c.id = p.category_id AND c.active = TRUE AND c.deleted_at IS NULL
                """).append(LIVE_VARIANT_PRICES);
        StringBuilder where = new StringBuilder(" WHERE p.status = 'ACTIVE' AND p.deleted_at IS NULL");

        Optional<String> fulltext = Optional.empty();
        if (criteria.query() != null && !criteria.query().isBlank()) {
            fulltext = FulltextQuery.booleanExpression(criteria.query());
            if (fulltext.isPresent()) {
                params.addValue("q", fulltext.get());
                where.append(" AND ").append(MATCH);
            } else {
                params.addValue("nameLike", FulltextQuery.likePattern(criteria.query()));
                where.append(" AND LOWER(p.name) LIKE :nameLike");
            }
        }
        if (criteria.categoryIds() != null) {
            if (criteria.categoryIds().isEmpty()) {
                return new ProductSearchResult(List.of(), 0);
            }
            params.addValue("categoryIds", criteria.categoryIds());
            where.append(" AND p.category_id IN (:categoryIds)");
        }
        if (criteria.minPriceMinor() != null) {
            params.addValue("minPrice", criteria.minPriceMinor());
            where.append(" AND pv.min_price >= :minPrice");
        }
        if (criteria.maxPriceMinor() != null) {
            params.addValue("maxPrice", criteria.maxPriceMinor());
            where.append(" AND pv.min_price <= :maxPrice");
        }
        if (criteria.veg() != null) {
            params.addValue("veg", criteria.veg());
            where.append(" AND p.veg = :veg");
        }
        if (criteria.tags() != null && !criteria.tags().isEmpty()) {
            params.addValue("tags", criteria.tags());
            where.append(" AND EXISTS (SELECT 1 FROM product_tags t WHERE t.product_id = p.id AND t.tag IN (:tags))");
        }
        if (criteria.inStockOnly()) {
            params.addValue("sellableCutoff", java.sql.Date.valueOf(sellabilityPolicy.cutoffDate()));
            where.append("""
                     AND EXISTS (SELECT 1 FROM product_variants v
                                 JOIN stock_batches sb ON sb.variant_id = v.id
                                 JOIN warehouses w ON w.id = sb.warehouse_id AND w.active = TRUE
                                 WHERE v.product_id = p.id AND v.active = TRUE AND v.deleted_at IS NULL
                                   AND sb.status = 'ACTIVE' AND sb.qc_status = 'PASSED'
                                   AND sb.expiry_date >= :sellableCutoff
                                   AND sb.qty_available - sb.qty_reserved > 0)""");
        }
        if (criteria.collectionId() != null) {
            params.addValue("collectionId", criteria.collectionId());
            from.append(" JOIN collection_products cp ON cp.product_id = p.id AND cp.collection_id = :collectionId\n");
        }

        Long total = jdbc.queryForObject("SELECT COUNT(*) " + from + where, params, Long.class);
        if (total == null || total == 0) {
            return new ProductSearchResult(List.of(), 0);
        }
        params.addValue("limit", size);
        params.addValue("offset", (long) page * size);
        String select = "SELECT p.id " + from + where + " ORDER BY " + orderBy(criteria, fulltext.isPresent())
                + " LIMIT :limit OFFSET :offset";
        List<Long> ids = jdbc.queryForList(select, params, Long.class);
        return new ProductSearchResult(ids, total);
    }

    @Override
    @Transactional(readOnly = true)
    public ProductSearchResult related(Long productId, Long categoryId, int limit) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("productId", productId)
                .addValue("categoryId", categoryId)
                .addValue("limit", limit);
        String sql = """
                SELECT p.id
                FROM products p
                JOIN categories c ON c.id = p.category_id AND c.active = TRUE AND c.deleted_at IS NULL
                """ + LIVE_VARIANT_PRICES + """
                LEFT JOIN (SELECT pt.product_id, COUNT(*) AS shared
                           FROM product_tags pt
                           WHERE pt.tag IN (SELECT tag FROM product_tags WHERE product_id = :productId)
                           GROUP BY pt.product_id) st ON st.product_id = p.id
                WHERE p.status = 'ACTIVE' AND p.deleted_at IS NULL AND p.id <> :productId
                  AND (p.category_id = :categoryId OR st.shared > 0)
                ORDER BY (p.category_id = :categoryId) DESC, COALESCE(st.shared, 0) DESC, p.popularity_score DESC, p.id DESC
                LIMIT :limit""";
        List<Long> ids = jdbc.queryForList(sql, params, Long.class);
        return new ProductSearchResult(ids, ids.size());
    }

    private static String orderBy(ProductSearchCriteria criteria, boolean hasFulltext) {
        ProductSort sort = criteria.sort();
        if (sort == null) {
            sort = hasFulltext ? ProductSort.RELEVANCE : ProductSort.POPULAR;
        }
        String tieBreak = ", p.id DESC";
        return switch (sort) {
            case RELEVANCE -> hasFulltext
                    ? MATCH + " DESC, p.popularity_score DESC" + tieBreak
                    : "p.popularity_score DESC" + tieBreak;
            case POPULAR -> "p.popularity_score DESC, p.published_at DESC" + tieBreak;
            case NEWEST -> "p.published_at DESC" + tieBreak;
            case PRICE_ASC -> "pv.min_price ASC" + tieBreak;
            case PRICE_DESC -> "pv.min_price DESC" + tieBreak;
            case FEATURED -> criteria.collectionId() != null
                    ? "cp.position ASC" + tieBreak
                    : "p.popularity_score DESC" + tieBreak;
        };
    }
}
