package com.biharibazaar.api.catalog.dto;

import com.biharibazaar.api.catalog.ai.AiProvider;
import com.biharibazaar.api.catalog.domain.ProductType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Rewrite one product field with AI, without sending photos again. Send what the form already holds so
 * the AI keeps the facts straight.
 */
@Schema(name = "DraftRewriteRequest", description = "Rewrite one field of the product form. No photos are sent, so it "
        + "is quick and cheap; facts come only from `productName`, `currentValue` and `details`")
public record DraftRewriteRequest(
        @Schema(example = "DESCRIPTION") @NotNull DraftRewriteField field,
        @Schema(description = "What to change. Empty means \"write a better version\"",
                example = "Make it shorter and mention it is a Chhath Puja offering")
        @Size(max = 300) String instruction,
        @Schema(description = "The field's value now, if any. For TAGS, comma-separated",
                example = "Traditional thekua made with wheat flour, jaggery and ghee, fried golden in Gaya.")
        @Size(max = 20000) String currentValue,
        @Schema(example = "Gaya Thekua") @Size(max = 160) String productName,
        @Schema(example = "FOOD") ProductType productType,
        @Schema(description = "Other facts from the form, such as the description, ingredients or fabric. The AI uses "
                + "only these facts", example = "Ingredients: wheat flour, jaggery, ghee, fennel. 500 g pack. Shelf life 60 days.")
        @Size(max = 5000) String details,
        @Schema(description = "Optional. Which AI to use; empty uses the server default", example = "GEMINI")
        AiProvider provider
) {
}
