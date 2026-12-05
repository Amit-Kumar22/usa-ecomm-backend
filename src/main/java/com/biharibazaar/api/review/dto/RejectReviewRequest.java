package com.biharibazaar.api.review.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(name = "RejectReviewRequest")
public record RejectReviewRequest(
        @Schema(description = "Shown to the author", example = "Please leave out the delivery person's phone number.")
        @NotBlank @Size(max = 500) String reason
) {
}
