package com.biharibazaar.api.review.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Set;

@Schema(name = "ReviewRequest")
public record ReviewRequest(
        @Schema(description = "Product publicId. Required when creating; ignored when editing")
        @Size(max = 36) String productId,
        @Schema(example = "5") @NotNull @Min(1) @Max(5) Integer rating,
        @Schema(example = "Tastes like home") @NotBlank @Size(max = 120) String title,
        @Schema(example = "Crisp, not too sweet, and it arrived well packed.") @NotBlank @Size(max = 4000) String body,
        @Schema(description = "Ids from POST /me/review-photos, at most 5. Leave out for none") @Size(max = 5)
        Set<@NotBlank @Size(max = 36) String> photoIds
) {
}
