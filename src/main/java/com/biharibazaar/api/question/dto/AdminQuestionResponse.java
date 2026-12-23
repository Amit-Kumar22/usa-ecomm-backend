package com.biharibazaar.api.question.dto;

import com.biharibazaar.api.question.domain.QuestionStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "AdminQuestion")
public record AdminQuestionResponse(
        String questionId,
        String productId,
        String productSlug,
        String productName,
        String question,
        String authorName,
        @Schema(description = "Asker's email; null after the account was deleted") String authorEmail,
        QuestionStatus status,
        String answer,
        String rejectionReason,
        @Schema(description = "Staff public id") String answeredBy,
        Instant askedAt,
        Instant answeredAt
) {
}
