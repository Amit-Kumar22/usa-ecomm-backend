package com.biharibazaar.api.question.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(name = "AnswerQuestionRequest")
public record AnswerQuestionRequest(
        @Schema(example = "Jaggery only, no refined sugar.") @NotBlank @Size(max = 2000) String answer
) {
}
