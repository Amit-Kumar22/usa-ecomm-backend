package com.biharibazaar.api.review.service;

import org.springframework.data.domain.Sort;

public enum ReviewSort {
    NEWEST(Sort.by(Sort.Order.desc("submittedAt"), Sort.Order.desc("id"))),
    HIGHEST(Sort.by(Sort.Order.desc("rating"), Sort.Order.desc("submittedAt"), Sort.Order.desc("id"))),
    LOWEST(Sort.by(Sort.Order.asc("rating"), Sort.Order.desc("submittedAt"), Sort.Order.desc("id"))),
    MOST_HELPFUL(Sort.by(Sort.Order.desc("helpfulCount"), Sort.Order.desc("submittedAt"), Sort.Order.desc("id")));

    private final Sort sort;

    ReviewSort(Sort sort) {
        this.sort = sort;
    }

    public Sort sort() {
        return sort;
    }
}
