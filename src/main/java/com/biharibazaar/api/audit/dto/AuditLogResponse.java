package com.biharibazaar.api.audit.dto;

import com.biharibazaar.api.audit.domain.AuditAction;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "AuditLog")
public record AuditLogResponse(
        String id,
        Instant createdAt,
        @Schema(description = "Staff member's user id") String actorId,
        @Schema(description = "Null if the user no longer exists") String actorEmail,
        @Schema(example = "ADMIN") String actorRoles,
        AuditAction action,
        @Schema(description = "Entity class, e.g. Product, ProductVariant, CustomerOrder, User", example = "ProductVariant")
        String entityType,
        @Schema(description = "The entity's public id (database id for the few without one)") String entityId,
        @Schema(description = "{field: {before, after}}. Secrets show as ***.",
                example = "{\"priceMinor\": {\"before\": 1299, \"after\": 1499}}") JsonNode changes,
        String requestMethod,
        String requestPath,
        String ipAddress,
        String userAgent,
        String traceId
) {
}
