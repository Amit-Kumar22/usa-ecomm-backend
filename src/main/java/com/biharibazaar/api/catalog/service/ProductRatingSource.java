package com.biharibazaar.api.catalog.service;

import com.biharibazaar.api.catalog.dto.RatingResponse;

import java.util.Collection;
import java.util.Map;

/**
 * Review ratings for product cards and pages; implemented by the review module.
 */
public interface ProductRatingSource {

    /**
     * @return a rating for each product id that has approved reviews; others are missing
     */
    Map<Long, RatingResponse> ratings(Collection<Long> productIds);
}
