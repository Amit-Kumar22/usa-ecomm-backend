package com.biharibazaar.api.segment.domain;

import java.util.List;

/**
 * All rules must match; a null rule is skipped. Orders and spend count paid orders only.
 */
public record SegmentRules(Integer minOrders, Integer maxOrders, Long minSpendMinor, Long maxSpendMinor,
                           Integer orderedWithinDays, Integer notOrderedForDays, Integer joinedWithinDays,
                           List<String> states, Boolean marketingOptIn) {
}
