package com.biharibazaar.api.catalog.dto;

import com.biharibazaar.api.catalog.ai.AiProvider;
import com.biharibazaar.api.catalog.domain.ProductType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

@Schema(name = "ProductDraftRequest", description = "Photos (already uploaded through the media API) and a few lines "
        + "of notes. For food, include a photo of the label so ingredients and nutrition can be read from it.")
public record ProductDraftRequest(
        @Schema(description = "READY media asset publicIds, in display order. At most 5 (AI_DRAFT max-images)")
        @NotEmpty @Size(max = 10) List<@NotBlank String> mediaAssetIds,
        @Schema(example = "Banarasi silk lehenga, maroon with gold zari, sizes S M L XL, semi-stitched, dry clean only")
        @Size(max = 2000) String notes,
        @Schema(description = "Optional. When set, the draft is for this type; otherwise the AI decides", example = "APPAREL")
        ProductType productType,
        @Schema(description = "Optional. Which AI fills the draft; one of `providers` from GET ai-draft. Empty uses "
                + "the server default", example = "GEMINI")
        AiProvider provider
) {
}
