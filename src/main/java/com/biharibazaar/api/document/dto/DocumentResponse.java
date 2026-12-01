package com.biharibazaar.api.document.dto;

import com.biharibazaar.api.document.domain.DocumentType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "OrderDocument")
public record DocumentResponse(
        @Schema(description = "Use it to download the PDF") String publicId,
        DocumentType type,
        @Schema(example = "CI-ORD-2026-000001") String documentNumber,
        @Schema(description = "Null for the customer invoice") String shipmentId,
        int sizeBytes,
        Instant createdAt
) {
}
