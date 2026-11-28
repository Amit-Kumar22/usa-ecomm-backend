package com.biharibazaar.api.procurement.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.procurement.dto.BankDetailsResponse;
import com.biharibazaar.api.procurement.dto.CancelRequest;
import com.biharibazaar.api.procurement.dto.PurchaseOrderFilter;
import com.biharibazaar.api.procurement.dto.PurchaseOrderRequest;
import com.biharibazaar.api.procurement.dto.PurchaseOrderResponse;
import com.biharibazaar.api.procurement.dto.SupplierRequest;
import com.biharibazaar.api.procurement.dto.SupplierResponse;
import com.biharibazaar.api.procurement.service.PurchaseOrderService;
import com.biharibazaar.api.procurement.service.SupplierService;
import com.biharibazaar.api.security.Role;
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
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Admin: procurement", description = "Suppliers and purchase orders (INR)")
@RestController
@RequestMapping(ApiPaths.ADMIN + "/procurement")
@PreAuthorize(Role.HAS_ADMIN)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "403", description = "Requires ADMIN or SUPER_ADMIN")
})
public class AdminProcurementController {

    private final SupplierService supplierService;
    private final PurchaseOrderService purchaseOrderService;

    @Operation(summary = "Search suppliers", description = "q matches name, code or city. Sortable by name, code, createdAt, rating.")
    @GetMapping("/suppliers")
    public PageResponse<SupplierResponse> suppliers(@RequestParam(required = false) String q,
                                                    @RequestParam(required = false) Boolean active,
                                                    @ParameterObject @PageableDefault(size = 20, sort = "name") Pageable pageable) {
        return supplierService.search(q, active, pageable);
    }

    @Operation(summary = "Get a supplier", description = "Bank account number is masked")
    @GetMapping("/suppliers/{supplierId}")
    public SupplierResponse supplier(@PathVariable String supplierId) {
        return supplierService.get(supplierId);
    }

    @Operation(summary = "Create a supplier", description = "Bank details are stored AES-256-GCM encrypted")
    @ApiResponse(responseCode = "201", description = "Created")
    @PostMapping("/suppliers")
    @ResponseStatus(HttpStatus.CREATED)
    public SupplierResponse createSupplier(@Valid @RequestBody SupplierRequest request) {
        return supplierService.create(request);
    }

    @Operation(summary = "Update a supplier", description = "Omit bankDetails to keep the stored ones")
    @PutMapping("/suppliers/{supplierId}")
    public SupplierResponse updateSupplier(@PathVariable String supplierId, @Valid @RequestBody SupplierRequest request) {
        return supplierService.update(supplierId, request);
    }

    @Operation(summary = "Delete a supplier", description = "Soft delete")
    @DeleteMapping("/suppliers/{supplierId}")
    public ResponseEntity<Void> deleteSupplier(@PathVariable String supplierId) {
        supplierService.delete(supplierId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Reveal bank details", description = "SUPER_ADMIN only; every access is logged")
    @GetMapping("/suppliers/{supplierId}/bank-details")
    @PreAuthorize(Role.HAS_SUPER_ADMIN)
    public BankDetailsResponse bankDetails(@PathVariable String supplierId) {
        return supplierService.revealBankDetails(supplierId);
    }

    @Operation(summary = "Search purchase orders")
    @GetMapping("/purchase-orders")
    public PageResponse<PurchaseOrderResponse> purchaseOrders(
            @Valid @ParameterObject PurchaseOrderFilter filter,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return purchaseOrderService.search(filter, pageable);
    }

    @Operation(summary = "Get a purchase order")
    @GetMapping("/purchase-orders/{purchaseOrderId}")
    public PurchaseOrderResponse purchaseOrder(@PathVariable String purchaseOrderId) {
        return purchaseOrderService.get(purchaseOrderId);
    }

    @Operation(summary = "Create a DRAFT purchase order")
    @ApiResponse(responseCode = "201", description = "Created")
    @PostMapping("/purchase-orders")
    @ResponseStatus(HttpStatus.CREATED)
    public PurchaseOrderResponse createPurchaseOrder(@Valid @RequestBody PurchaseOrderRequest request) {
        return purchaseOrderService.create(request);
    }

    @Operation(summary = "Replace a DRAFT purchase order")
    @ApiResponse(responseCode = "422", description = "Not a DRAFT")
    @PutMapping("/purchase-orders/{purchaseOrderId}")
    public PurchaseOrderResponse updatePurchaseOrder(@PathVariable String purchaseOrderId,
                                                     @Valid @RequestBody PurchaseOrderRequest request) {
        return purchaseOrderService.update(purchaseOrderId, request);
    }

    @Operation(summary = "Send to supplier", description = "DRAFT -> SENT; goods can then be received")
    @PostMapping("/purchase-orders/{purchaseOrderId}/send")
    public PurchaseOrderResponse send(@PathVariable String purchaseOrderId) {
        return purchaseOrderService.send(purchaseOrderId);
    }

    @Operation(summary = "Cancel", description = "Only DRAFT or SENT orders without receipts")
    @PostMapping("/purchase-orders/{purchaseOrderId}/cancel")
    public PurchaseOrderResponse cancel(@PathVariable String purchaseOrderId, @Valid @RequestBody CancelRequest request) {
        return purchaseOrderService.cancel(purchaseOrderId, request);
    }
}
