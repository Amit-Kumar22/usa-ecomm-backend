package com.biharibazaar.api.segment.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(name = "Segment")
public record SegmentResponse(String segmentId, String name, String description, Integer minOrders, Integer maxOrders,
                              MoneyResponse minSpend, MoneyResponse maxSpend, Integer orderedWithinDays,
                              Integer notOrderedForDays, Integer joinedWithinDays, List<String> states,
                              Boolean marketingOptIn,
                              @Schema(description = "Customers in it now") long customerCount,
                              @Schema(description = "Coupons only these customers can use") List<String> couponCodes,
                              Instant createdAt, Instant updatedAt) {
}
