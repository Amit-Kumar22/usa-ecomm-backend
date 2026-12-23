package com.biharibazaar.api.question.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(name = "AskQuestionRequest")
public record AskQuestionRequest(
        @Schema(description = "Product public id") @NotBlank String productId,
        @Schema(example = "Is this thekua made with jaggery or sugar?") @NotBlank @Size(min = 10, max = 500) String question
) {
}
