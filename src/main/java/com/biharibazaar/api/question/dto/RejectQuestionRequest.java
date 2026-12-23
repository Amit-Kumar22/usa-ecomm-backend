package com.biharibazaar.api.question.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(name = "RejectQuestionRequest")
public record RejectQuestionRequest(
        @Schema(description = "Shown to the asker", example = "Please contact support for order questions.")
        @NotBlank @Size(max = 500) String reason
) {
}
