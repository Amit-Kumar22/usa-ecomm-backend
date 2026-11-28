package com.biharibazaar.api.inventory.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.inventory.dto.AdjustmentRequest;
import com.biharibazaar.api.inventory.dto.AdjustmentResponse;
import com.biharibazaar.api.inventory.dto.BatchResponse;
import com.biharibazaar.api.inventory.dto.QcRequest;
import com.biharibazaar.api.inventory.dto.StockLookupResponse;
import com.biharibazaar.api.inventory.dto.WriteOffRequest;
import com.biharibazaar.api.inventory.service.WarehouseStockService;
import com.biharibazaar.api.procurement.dto.GoodsReceiptRequest;
import com.biharibazaar.api.procurement.dto.GoodsReceiptResponse;
import com.biharibazaar.api.procurement.dto.PurchaseOrderFilter;
import com.biharibazaar.api.procurement.dto.PurchaseOrderResponse;
import com.biharibazaar.api.procurement.service.GoodsReceiptService;
import com.biharibazaar.api.procurement.service.PurchaseOrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Warehouse", description = "Receiving, QC, write-offs, adjustments and stock lookup (WAREHOUSE_STAFF, ADMIN)")
@RestController
@RequestMapping(ApiPaths.WAREHOUSE)
@PreAuthorize("hasAnyRole('WAREHOUSE_STAFF','ADMIN','SUPER_ADMIN')")
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "403", description = "Requires WAREHOUSE_STAFF, ADMIN or SUPER_ADMIN")
})
public class WarehouseOperationsController {

    private final GoodsReceiptService goodsReceiptService;
    private final PurchaseOrderService purchaseOrderService;
    private final WarehouseStockService stockService;

    @Operation(summary = "Purchase orders awaiting delivery", description = "Filter by status, e.g. SENT or PARTIALLY_RECEIVED")
    @GetMapping("/purchase-orders")
    public PageResponse<PurchaseOrderResponse> purchaseOrders(
            @Valid @ParameterObject PurchaseOrderFilter filter,
            @ParameterObject @PageableDefault(size = 20, sort = "expectedDate", direction = Sort.Direction.ASC) Pageable pageable) {
        return purchaseOrderService.search(filter, pageable);
    }

    @Operation(summary = "Get a purchase order with outstanding quantities")
    @GetMapping("/purchase-orders/{purchaseOrderId}")
    public PurchaseOrderResponse purchaseOrder(@PathVariable String purchaseOrderId) {
        return purchaseOrderService.get(purchaseOrderId);
    }

    @Operation(summary = "Receive goods (GRN)", description = "Creates one QC-pending batch per line; stock becomes sellable after QC PASSED.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Goods receipt with created batches"),
            @ApiResponse(responseCode = "400", description = "Over-receipt or invalid line"),
            @ApiResponse(responseCode = "409", description = "BATCH_ALREADY_EXISTS"),
            @ApiResponse(responseCode = "422", description = "Purchase order not receivable, or batch already expired")
    })
    @PostMapping("/goods-receipts")
    @ResponseStatus(HttpStatus.CREATED)
    public GoodsReceiptResponse receive(@Valid @RequestBody GoodsReceiptRequest request) {
        return goodsReceiptService.receive(request);
    }

    @Operation(summary = "Record a quality check", description = "PASSED makes the batch sellable; FAILED writes it off as damaged.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Batch after QC"),
            @ApiResponse(responseCode = "422", description = "Already checked")
    })
    @PostMapping("/batches/{batchId}/qc")
    public BatchResponse qc(@PathVariable String batchId, @Valid @RequestBody QcRequest request) {
        return stockService.recordQc(batchId, request);
    }

    @Operation(summary = "Write off damaged or expired units")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Batch after write-off"),
            @ApiResponse(responseCode = "409", description = "INSUFFICIENT_STOCK: more than the unreserved quantity")
    })
    @PostMapping("/batches/{batchId}/write-offs")
    public BatchResponse writeOff(@PathVariable String batchId, @Valid @RequestBody WriteOffRequest request) {
        return stockService.writeOff(batchId, request);
    }

    @Operation(summary = "Adjust a batch count",
            description = "Applied immediately when |qty| x unit cost is within the threshold; otherwise PENDING_APPROVAL for an ADMIN.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "APPLIED or PENDING_APPROVAL"),
            @ApiResponse(responseCode = "409", description = "INSUFFICIENT_STOCK: would reduce below reserved stock")
    })
    @PostMapping("/stock-adjustments")
    @ResponseStatus(HttpStatus.CREATED)
    public AdjustmentResponse adjust(@Valid @RequestBody AdjustmentRequest request) {
        return stockService.requestAdjustment(request);
    }

    @Operation(summary = "Look up stock by SKU or barcode", description = "Totals plus every batch in FEFO order")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Stock"),
            @ApiResponse(responseCode = "404", description = "Unknown SKU or barcode")
    })
    @GetMapping("/stock")
    public StockLookupResponse lookup(@RequestParam(required = false) String sku,
                                      @RequestParam(required = false) String barcode) {
        return stockService.lookup(sku, barcode);
    }
}
