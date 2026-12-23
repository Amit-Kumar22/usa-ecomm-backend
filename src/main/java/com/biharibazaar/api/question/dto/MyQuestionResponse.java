package com.biharibazaar.api.question.dto;

import com.biharibazaar.api.question.domain.QuestionStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "MyQuestion")
public record MyQuestionResponse(
        String questionId,
        String productId,
        String productSlug,
        String productName,
        String question,
        QuestionStatus status,
        String answer,
        @Schema(description = "Why it was not published, when REJECTED") String rejectionReason,
        Instant askedAt,
        Instant answeredAt
) {
}
