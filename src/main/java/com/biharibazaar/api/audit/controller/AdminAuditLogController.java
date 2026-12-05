package com.biharibazaar.api.audit.controller;

import com.biharibazaar.api.audit.domain.AuditAction;
import com.biharibazaar.api.audit.dto.AuditLogResponse;
import com.biharibazaar.api.audit.service.AuditLogService;
import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@Tag(name = "Admin: audit log", description = "Who changed what: products, prices, stock, orders, refunds, users and "
        + "settings, by staff. Roles: ADMIN, SUPER_ADMIN")
@RestController
@Validated
@RequestMapping(ApiPaths.ADMIN + "/audit-logs")
@PreAuthorize(Role.HAS_ADMIN)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "403", description = "Requires ADMIN or SUPER_ADMIN")
})
public class AdminAuditLogController {

    private final AuditLogService service;

    @Operation(summary = "Search the audit log", description = "Newest first. All filters are optional.")
    @ApiResponse(responseCode = "200", description = "A page of entries")
    @GetMapping
    public PageResponse<AuditLogResponse> search(
            @Parameter(description = "Entity class, e.g. Product, ProductVariant, CustomerOrder, Refund, User, "
                    + "StockAdjustment, StoreSettings") @RequestParam(required = false) String entityType,
            @Parameter(description = "The entity's public id") @RequestParam(required = false) String entityId,
            @Parameter(description = "Staff member's user id") @RequestParam(required = false) String actorId,
            @RequestParam(required = false) AuditAction action,
            @Parameter(description = "From this time (inclusive), ISO-8601") @RequestParam(required = false) Instant from,
            @Parameter(description = "Before this time, ISO-8601") @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.search(new AuditLogService.Filter(entityType, entityId, actorId, action, from, to), page, size);
    }
}
