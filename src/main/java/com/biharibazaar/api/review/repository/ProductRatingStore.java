package com.biharibazaar.api.review.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/**
 * The {@code product_rating_stats} table: counts of approved reviews per product.
 */
@Repository
@RequiredArgsConstructor
public class ProductRatingStore {

    private final NamedParameterJdbcTemplate jdbc;

    /**
     * Locks the product's row, creating it if needed. Every change to an approved review takes this lock
     * first, so concurrent moderations of one product are counted one after the other.
     */
    public void lock(Long productId, Instant now) {
        MapSqlParameterSource params = new MapSqlParameterSource("productId", productId).addValue("now", Timestamp.from(now));
        jdbc.update("""
                INSERT INTO product_rating_stats (product_id, updated_at) VALUES (:productId, :now)
                ON DUPLICATE KEY UPDATE product_id = product_id""", params);
        jdbc.queryForObject("SELECT product_id FROM product_rating_stats WHERE product_id = :productId FOR UPDATE",
                params, Long.class);
    }

    /**
     * Counts the product's approved reviews again. Call after {@link #lock}.
     */
    public void recalculate(Long productId, Instant now) {
        jdbc.update("""
                UPDATE product_rating_stats s
                JOIN (SELECT COUNT(*) AS review_count, COALESCE(SUM(rating), 0) AS rating_sum,
                             COALESCE(SUM(rating = 1), 0) AS c1, COALESCE(SUM(rating = 2), 0) AS c2,
                             COALESCE(SUM(rating = 3), 0) AS c3, COALESCE(SUM(rating = 4), 0) AS c4,
                             COALESCE(SUM(rating = 5), 0) AS c5
                      FROM product_reviews
                      WHERE product_id = :productId AND status = 'APPROVED' AND deleted_at IS NULL) r
                SET s.review_count = r.review_count, s.rating_sum = r.rating_sum, s.count_1 = r.c1, s.count_2 = r.c2,
                    s.count_3 = r.c3, s.count_4 = r.c4, s.count_5 = r.c5, s.updated_at = :now
                WHERE s.product_id = :productId""",
                new MapSqlParameterSource("productId", productId).addValue("now", Timestamp.from(now)));
    }

    public Map<Long, Stats> find(Collection<Long> productIds) {
        Map<Long, Stats> stats = new HashMap<>();
        if (productIds.isEmpty()) {
            return stats;
        }
        jdbc.query("""
                SELECT product_id, review_count, rating_sum, count_1, count_2, count_3, count_4, count_5
                FROM product_rating_stats WHERE product_id IN (:ids)""",
                new MapSqlParameterSource("ids", productIds),
                (rs) -> {
                    stats.put(rs.getLong("product_id"), new Stats(rs.getInt("review_count"), rs.getInt("rating_sum"),
                            new int[]{rs.getInt("count_1"), rs.getInt("count_2"), rs.getInt("count_3"),
                                    rs.getInt("count_4"), rs.getInt("count_5")}));
                });
        return stats;
    }

    /**
     * @param counts approved reviews with 1 to 5 stars, at index 0 to 4
     */
    public record Stats(int count, int sum, int[] counts) {
    }
}
