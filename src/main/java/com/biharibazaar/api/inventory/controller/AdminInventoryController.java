package com.biharibazaar.api.inventory.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.inventory.domain.AdjustmentStatus;
import com.biharibazaar.api.inventory.dto.AdjustmentDecisionRequest;
import com.biharibazaar.api.inventory.dto.AdjustmentResponse;
import com.biharibazaar.api.inventory.dto.BatchFilter;
import com.biharibazaar.api.inventory.dto.BatchResponse;
import com.biharibazaar.api.inventory.dto.MovementFilter;
import com.biharibazaar.api.inventory.dto.MovementResponse;
import com.biharibazaar.api.inventory.dto.StockSummaryResponse;
import com.biharibazaar.api.inventory.dto.ThresholdRequest;
import com.biharibazaar.api.inventory.dto.WarehouseRequest;
import com.biharibazaar.api.inventory.dto.WarehouseResponse;
import com.biharibazaar.api.inventory.service.InventoryAdminService;
import com.biharibazaar.api.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Tag(name = "Admin: inventory", description = "Stock dashboard, batches, ledger, approvals and warehouses")
@RestController
@RequestMapping(ApiPaths.ADMIN + "/inventory")
@PreAuthorize(Role.HAS_ADMIN)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "403", description = "Requires ADMIN or SUPER_ADMIN")
})
public class AdminInventoryController {

    private final InventoryAdminService service;

    @Operation(summary = "Stock by SKU", description = "On-hand, reserved, damaged, sellable and status per SKU. lowStock=true lists only SKUs at or below threshold.")
    @GetMapping("/stock")
    public PageResponse<StockSummaryResponse> stock(@RequestParam(required = false) String q,
                                                   @RequestParam(defaultValue = "false") boolean lowStock,
                                                   @RequestParam(defaultValue = "0") @Min(0) int page,
                                                   @RequestParam(defaultValue = "50") @Min(1) @Max(100) int size) {
        return service.stockBySku(q, lowStock, page, size);
    }

    @Operation(summary = "Export stock by SKU as CSV")
    @GetMapping(value = "/stock/export", produces = "text/csv")
    public void exportStock(HttpServletResponse response) throws IOException {
        Writer writer = csv(response, "stock");
        service.exportStock(writer);
        writer.flush();
    }

    @Operation(summary = "Batches", description = "Sortable by expiryDate, createdAt, batchNo")
    @GetMapping("/batches")
    public PageResponse<BatchResponse> batches(@Valid @ParameterObject BatchFilter filter,
                                               @ParameterObject @PageableDefault(size = 50, sort = "expiryDate",
                                                       direction = Sort.Direction.ASC) Pageable pageable) {
        return service.batches(filter, pageable);
    }

    @Operation(summary = "Batches near expiry", description = "Active batches with stock expiring within `days` (default from config)")
    @GetMapping("/near-expiry")
    public PageResponse<BatchResponse> nearExpiry(@RequestParam(required = false) @Min(1) @Max(365) Integer days,
                                                  @RequestParam(defaultValue = "0") @Min(0) int page,
                                                  @RequestParam(defaultValue = "50") @Min(1) @Max(100) int size) {
        return service.nearExpiry(days, page, size);
    }

    @Operation(summary = "Stock movement history", description = "The immutable ledger. Sortable by occurredAt, movementType.")
    @GetMapping("/movements")
    public PageResponse<MovementResponse> movements(@Valid @ParameterObject MovementFilter filter,
                                                    @ParameterObject @PageableDefault(size = 50, sort = "occurredAt",
                                                            direction = Sort.Direction.DESC) Pageable pageable) {
        return service.movements(filter, pageable);
    }

    @Operation(summary = "Export stock movements as CSV", description = "Same filters as the list")
    @GetMapping(value = "/movements/export", produces = "text/csv")
    public void exportMovements(@Valid @ParameterObject MovementFilter filter, HttpServletResponse response) throws IOException {
        Writer writer = csv(response, "stock-movements");
        service.exportMovements(filter, writer);
        writer.flush();
    }

    @Operation(summary = "Stock adjustments", description = "status=PENDING_APPROVAL for the approval queue")
    @GetMapping("/adjustments")
    public PageResponse<AdjustmentResponse> adjustments(@RequestParam(required = false) AdjustmentStatus status,
                                                        @ParameterObject @PageableDefault(size = 20, sort = "createdAt",
                                                                direction = Sort.Direction.DESC) Pageable pageable) {
        return service.adjustments(status, pageable);
    }

    @Operation(summary = "Approve and apply an adjustment", description = "The approver must not be the requester")
    @ApiResponse(responseCode = "422", description = "Not pending, or self-approval; 409 INSUFFICIENT_STOCK if it would go below reserved stock")
    @PostMapping("/adjustments/{adjustmentId}/approve")
    public AdjustmentResponse approve(@PathVariable String adjustmentId,
                                      @Valid @RequestBody(required = false) AdjustmentDecisionRequest request) {
        return service.approveAdjustment(adjustmentId, request);
    }

    @Operation(summary = "Reject an adjustment")
    @PostMapping("/adjustments/{adjustmentId}/reject")
    public AdjustmentResponse reject(@PathVariable String adjustmentId,
                                     @Valid @RequestBody(required = false) AdjustmentDecisionRequest request) {
        return service.rejectAdjustment(adjustmentId, request);
    }

    @Operation(summary = "Set a variant's low-stock threshold")
    @PutMapping("/variants/{variantId}/threshold")
    public StockSummaryResponse threshold(@PathVariable String variantId, @Valid @RequestBody ThresholdRequest request) {
        return service.setLowStockThreshold(variantId, request);
    }

    @Operation(summary = "List warehouses")
    @GetMapping("/warehouses")
    public List<WarehouseResponse> warehouses() {
        return service.warehouses();
    }

    @Operation(summary = "Create a warehouse", description = "e.g. a future US fulfilment hub")
    @PostMapping("/warehouses")
    @ResponseStatus(HttpStatus.CREATED)
    public WarehouseResponse createWarehouse(@Valid @RequestBody WarehouseRequest request) {
        return service.createWarehouse(request);
    }

    @Operation(summary = "Update a warehouse", description = "code and type cannot change")
    @PutMapping("/warehouses/{warehouseId}")
    public WarehouseResponse updateWarehouse(@PathVariable String warehouseId, @Valid @RequestBody WarehouseRequest request) {
        return service.updateWarehouse(warehouseId, request);
    }

    private static Writer csv(HttpServletResponse response, String name) throws IOException {
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(name + ".csv").build().toString());
        Writer writer = new OutputStreamWriter(response.getOutputStream(), StandardCharsets.UTF_8);
        writer.write('﻿');
        return writer;
    }
}
