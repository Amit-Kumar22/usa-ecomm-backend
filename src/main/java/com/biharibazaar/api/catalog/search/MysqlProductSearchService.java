package com.biharibazaar.api.catalog.search;

import com.biharibazaar.api.catalog.service.SizeOrder;
import com.biharibazaar.api.inventory.service.SellabilityPolicy;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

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

    private static final RowMapper<ProductFacets.Value> FACET = (rs, row) -> new ProductFacets.Value(rs.getString("facet_value"),
            rs.getString("hex"), rs.getLong("n"));

    private final NamedParameterJdbcTemplate jdbc;
    private final SellabilityPolicy sellabilityPolicy;

    @Override
    @Transactional(readOnly = true)
    public ProductSearchResult search(ProductSearchCriteria criteria, int page, int size) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        Optional<Filter> filter = filter(criteria, params, true);
        if (filter.isEmpty()) {
            return new ProductSearchResult(List.of(), 0);
        }
        String from = filter.get().from();
        String where = filter.get().where();
        Long total = jdbc.queryForObject("SELECT COUNT(*) " + from + where, params, Long.class);
        if (total == null || total == 0) {
            return new ProductSearchResult(List.of(), 0);
        }
        params.addValue("limit", size);
        params.addValue("offset", (long) page * size);
        String select = "SELECT p.id " + from + where + " ORDER BY " + orderBy(criteria, filter.get().fulltext())
                + " LIMIT :limit OFFSET :offset";
        List<Long> ids = jdbc.queryForList(select, params, Long.class);
        return new ProductSearchResult(ids, total);
    }

    @Override
    @Transactional(readOnly = true)
    public ProductFacets facets(ProductSearchCriteria criteria) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        Optional<Filter> filter = filter(criteria, params, false);
        if (filter.isEmpty()) {
            return ProductFacets.EMPTY;
        }
        String from = filter.get().from();
        String where = filter.get().where();
        String variants = " JOIN product_variants fv ON fv.product_id = p.id AND fv.active = TRUE AND fv.deleted_at IS NULL ";
        List<ProductFacets.Value> sizes = jdbc.query("SELECT fv.size_label AS facet_value, NULL AS hex, COUNT(DISTINCT p.id) AS n "
                        + from + variants + where + " AND fv.size_label IS NOT NULL GROUP BY fv.size_label", params, FACET).stream()
                .sorted(Comparator.comparing(ProductFacets.Value::value, SizeOrder.COMPARATOR)).toList();
        List<ProductFacets.Value> colours = jdbc.query("SELECT MIN(fv.colour) AS facet_value, MAX(fv.colour_hex) AS hex, "
                        + "COUNT(DISTINCT p.id) AS n " + from + variants + where
                        + " AND fv.colour IS NOT NULL GROUP BY LOWER(fv.colour) ORDER BY n DESC, facet_value", params, FACET);
        List<ProductFacets.Value> fabrics = jdbc.query("SELECT MIN(p.fabric) AS facet_value, NULL AS hex, COUNT(*) AS n " + from
                + where + " AND p.fabric IS NOT NULL GROUP BY LOWER(p.fabric) ORDER BY n DESC, facet_value", params, FACET);
        return new ProductFacets(sizes, colours, fabrics);
    }

    /**
     * The FROM and WHERE parts shared by search and facets; empty when nothing can match.
     *
     * @param attributes whether to apply the size, colour and fabric filters (facets leave them out
     *                   so that every choice stays visible)
     */
    private Optional<Filter> filter(ProductSearchCriteria criteria, MapSqlParameterSource params, boolean attributes) {
        StringBuilder from = new StringBuilder("""
                FROM products p
                JOIN categories c ON c.id = p.category_id AND c.active = TRUE AND c.deleted_at IS NULL
                """).append(LIVE_VARIANT_PRICES);
        StringBuilder where = new StringBuilder(" WHERE p.status = 'ACTIVE' AND p.deleted_at IS NULL");

        boolean fulltext = false;
        if (criteria.query() != null && !criteria.query().isBlank()) {
            Optional<String> expression = FulltextQuery.booleanExpression(criteria.query());
            if (expression.isPresent()) {
                fulltext = true;
                params.addValue("q", expression.get());
                where.append(" AND ").append(MATCH);
            } else {
                params.addValue("nameLike", FulltextQuery.likePattern(criteria.query()));
                where.append(" AND LOWER(p.name) LIKE :nameLike");
            }
        }
        if (criteria.categoryIds() != null) {
            if (criteria.categoryIds().isEmpty()) {
                return Optional.empty();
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
        if (criteria.productType() != null) {
            params.addValue("productType", criteria.productType().name());
            where.append(" AND p.product_type = :productType");
        }
        if (criteria.gender() != null) {
            params.addValue("gender", criteria.gender().name());
            where.append(" AND p.gender = :gender");
        }
        if (criteria.tags() != null && !criteria.tags().isEmpty()) {
            params.addValue("tags", criteria.tags());
            where.append(" AND EXISTS (SELECT 1 FROM product_tags t WHERE t.product_id = p.id AND t.tag IN (:tags))");
        }
        if (attributes && notEmpty(criteria.sizes())) {
            params.addValue("sizes", criteria.sizes());
            where.append(" AND EXISTS (SELECT 1 FROM product_variants sv WHERE sv.product_id = p.id AND sv.active = TRUE"
                    + " AND sv.deleted_at IS NULL AND LOWER(sv.size_label) IN (:sizes))");
        }
        if (attributes && notEmpty(criteria.colours())) {
            params.addValue("colours", criteria.colours());
            where.append(" AND EXISTS (SELECT 1 FROM product_variants cv WHERE cv.product_id = p.id AND cv.active = TRUE"
                    + " AND cv.deleted_at IS NULL AND LOWER(cv.colour) IN (:colours))");
        }
        if (attributes && notEmpty(criteria.fabrics())) {
            params.addValue("fabrics", criteria.fabrics());
            where.append(" AND LOWER(p.fabric) IN (:fabrics)");
        }
        if (criteria.inStockOnly()) {
            params.addValue("sellableCutoff", java.sql.Date.valueOf(sellabilityPolicy.cutoffDate()));
            where.append("""
                     AND EXISTS (SELECT 1 FROM product_variants v
                                 JOIN stock_batches sb ON sb.variant_id = v.id
                                 JOIN warehouses w ON w.id = sb.warehouse_id AND w.active = TRUE
                                 WHERE v.product_id = p.id AND v.active = TRUE AND v.deleted_at IS NULL
                                   AND sb.status = 'ACTIVE' AND sb.qc_status = 'PASSED'
                                   AND (sb.expiry_date IS NULL OR sb.expiry_date >= :sellableCutoff)
                                   AND sb.qty_available - sb.qty_reserved > 0)""");
        }
        if (criteria.collectionId() != null) {
            params.addValue("collectionId", criteria.collectionId());
            from.append(" JOIN collection_products cp ON cp.product_id = p.id AND cp.collection_id = :collectionId\n");
        }
        return Optional.of(new Filter(from.toString(), where.toString(), fulltext));
    }

    private static boolean notEmpty(Set<String> values) {
        return values != null && !values.isEmpty();
    }

    private record Filter(String from, String where, boolean fulltext) {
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
