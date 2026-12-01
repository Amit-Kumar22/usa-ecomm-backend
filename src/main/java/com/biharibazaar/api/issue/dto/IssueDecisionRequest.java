package com.biharibazaar.api.issue.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(name = "IssueDecisionRequest")
public record IssueDecisionRequest(
        @Schema(description = "Shown to the customer", example = "Sorry about this. A new pack is on its way.")
        @NotBlank @Size(max = 1000) String note
) {
}
