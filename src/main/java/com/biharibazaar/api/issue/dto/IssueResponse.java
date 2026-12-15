package com.biharibazaar.api.issue.dto;

import com.biharibazaar.api.issue.domain.IssueStatus;
import com.biharibazaar.api.issue.domain.IssueType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(name = "Issue")
public record IssueResponse(
        String publicId,
        IssueType type,
        String description,
        IssueStatus status,
        List<Item> items,
        @Schema(description = "Download each one with its photo endpoint") List<String> photoIds,
        @Schema(description = "Our answer, once decided") String resolutionNote,
        Instant decidedAt,
        Instant createdAt
) {

    @Schema(name = "IssueItem")
    public record Item(String variantId, String sku, String productName, String variantName, int quantity,
                       @Schema(description = "SIZE_EXCHANGE: the size wanted instead") Exchange exchange) {
    }

    @Schema(name = "IssueExchange")
    public record Exchange(String variantId, String sku, String variantName) {
    }
}
