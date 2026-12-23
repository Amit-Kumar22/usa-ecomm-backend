package com.biharibazaar.api.question.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "PublicQuestion")
public record PublicQuestionResponse(
        String questionId,
        String question,
        @Schema(example = "Asha K.") String authorName,
        Instant askedAt,
        String answer,
        Instant answeredAt
) {
}
