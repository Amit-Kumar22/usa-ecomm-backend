package com.biharibazaar.api.issue.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "AdminIssue")
public record AdminIssueResponse(
        IssueResponse issue,
        String orderId,
        String orderNumber,
        @Schema(description = "Staff member who decided") String decidedBy
) {
}
