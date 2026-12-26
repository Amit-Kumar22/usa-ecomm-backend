package com.biharibazaar.api.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.Set;

@Schema(name = "DraftRewriteResponse", description = "New versions of one field; nothing is saved. Show them and let "
        + "the admin pick one")
public record DraftRewriteResponse(
        @Schema(example = "DESCRIPTION") DraftRewriteField field,
        @Schema(description = "Up to 3 alternatives, best first. Empty for TAGS",
                example = "[\"Golden, crunchy thekua from Gaya, made the Chhath Puja way with wheat flour, jaggery and ghee.\"]")
        List<String> options,
        @Schema(description = "TAGS only: the suggested tags", example = "[\"chhath-puja\", \"thekua\", \"bihari-sweets\"]")
        Set<String> tags,
        @Schema(example = "gemini / gemini-3.6-flash") String generatedBy
) {
}
