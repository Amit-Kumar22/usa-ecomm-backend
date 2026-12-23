package com.biharibazaar.api.segment.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "SegmentCustomer")
public record SegmentCustomerResponse(String userId, String email, String fullName, boolean marketingOptIn,
                                      long paidOrders, MoneyResponse spent, Instant lastOrderAt, Instant joinedAt) {
}
