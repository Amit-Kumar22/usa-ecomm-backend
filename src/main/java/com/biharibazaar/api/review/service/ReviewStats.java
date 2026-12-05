package com.biharibazaar.api.review.service;

import com.biharibazaar.api.catalog.dto.RatingResponse;
import com.biharibazaar.api.catalog.service.CatalogCacheInvalidator;
import com.biharibazaar.api.catalog.service.ProductRatingSource;
import com.biharibazaar.api.review.dto.RatingSummaryResponse;
import com.biharibazaar.api.review.repository.ProductRatingStore;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Keeps each product's average rating and review count in step with its approved reviews.
 */
@Component
@RequiredArgsConstructor
public class ReviewStats implements ProductRatingSource {

    private final ProductRatingStore store;
    private final EntityManager entityManager;
    private final CatalogCacheInvalidator cacheInvalidator;
    private final Clock clock;

    /**
     * Counts the product's approved reviews again, after one of them was approved, changed or removed.
     * Must run in the transaction that made the change, after the review row was locked.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void refresh(Long productId) {
        Instant now = Instant.now(clock);
        // The counts are read with plain SQL, which does not see unsaved entity changes.
        entityManager.flush();
        store.lock(productId, now);
        store.recalculate(productId, now);
        cacheInvalidator.invalidateAfterCommit();
    }

    @Override
    public Map<Long, RatingResponse> ratings(Collection<Long> productIds) {
        return store.find(productIds).entrySet().stream()
                .filter(entry -> entry.getValue().count() > 0)
                .collect(Collectors.toMap(Map.Entry::getKey,
                        entry -> RatingResponse.of(entry.getValue().count(), entry.getValue().sum())));
    }

    public RatingSummaryResponse summary(Long productId) {
        ProductRatingStore.Stats stats = store.find(List.of(productId)).get(productId);
        Map<Integer, Integer> distribution = new LinkedHashMap<>();
        for (int stars = 5; stars >= 1; stars--) {
            distribution.put(stars, stats == null ? 0 : stats.counts()[stars - 1]);
        }
        RatingResponse rating = stats == null ? RatingResponse.NONE : RatingResponse.of(stats.count(), stats.sum());
        return new RatingSummaryResponse(rating.average(), rating.count(), distribution);
    }
}
