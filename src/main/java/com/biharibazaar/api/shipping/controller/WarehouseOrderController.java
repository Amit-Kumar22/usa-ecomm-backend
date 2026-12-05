package com.biharibazaar.api.shipping.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.document.dto.DocumentResponse;
import com.biharibazaar.api.document.service.OrderDocumentService;
import com.biharibazaar.api.order.domain.OrderStatus;
import com.biharibazaar.api.security.CurrentUser;
import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.shipping.dto.BookShipmentRequest;
import com.biharibazaar.api.shipping.dto.PackRequest;
import com.biharibazaar.api.shipping.dto.PriorNoticeRequest;
import com.biharibazaar.api.shipping.dto.ScanRequest;
import com.biharibazaar.api.shipping.dto.ShippingCostRequest;
import com.biharibazaar.api.shipping.dto.TrackingUpdateRequest;
import com.biharibazaar.api.shipping.dto.WarehouseOrderResponse;
import com.biharibazaar.api.shipping.dto.WarehouseOrderSummary;
import com.biharibazaar.api.shipping.service.FulfilmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Warehouse: orders", description = "Pick, pack and ship. Roles: WAREHOUSE_STAFF, ADMIN, SUPER_ADMIN. Works on "
        + "the order's open parcel: the original one, or a replacement.")
@RestController
@RequestMapping(ApiPaths.WAREHOUSE)
@PreAuthorize(Role.HAS_WAREHOUSE)
@Validated
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "200", description = "The order after the request"),
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "403", description = "Requires a warehouse or admin role"),
        @ApiResponse(responseCode = "404", description = "Not found"),
        @ApiResponse(responseCode = "409", description = "NO_OPEN_SHIPMENT or SHIPMENT_STATE_CONFLICT (also when the order is "
                + "on hold, cancelled or refunded)")
})
public class WarehouseOrderController {

    private final FulfilmentService service;
    private final OrderDocumentService documentService;

    @Operation(summary = "List orders to pick, pack or ship", description = "Oldest payment first. Without a status, orders "
            + "with an open replacement parcel are included.")
    @GetMapping("/orders")
    public PageResponse<WarehouseOrderSummary> queue(
            @Parameter(description = "PAID, PROCESSING or PACKED") @RequestParam(required = false) OrderStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.queue(status, page, size);
    }

    @Operation(summary = "Get an order with its pick list and parcel")
    @GetMapping("/orders/{orderId}")
    public WarehouseOrderResponse get(@PathVariable String orderId) {
        return service.get(orderId);
    }

    @Operation(summary = "1. Start picking", description = "Creates the pick list (first-expiry-first-out) and moves a PAID "
            + "order to PROCESSING. Batches that can no longer be used are replaced. Safe to repeat.")
    @ApiResponse(responseCode = "409", description = "NO_OPEN_SHIPMENT, STOCK_NOT_ALLOCATED, INSUFFICIENT_STOCK or "
            + "SHIPMENT_STATE_CONFLICT")
    @PostMapping("/orders/{orderId}/start-picking")
    public WarehouseOrderResponse startPicking(@PathVariable String orderId) {
        return service.startPicking(CurrentUser.publicId(), orderId);
    }

    @Operation(summary = "2. Scan an item", description = "Confirms units by SKU or barcode. Every scan counts, so do not "
            + "repeat one without checking the pick list.")
    @ApiResponse(responseCode = "422", description = "PICK_MISMATCH: wrong item, wrong batch or too many")
    @PostMapping("/orders/{orderId}/scan")
    public WarehouseOrderResponse scan(@PathVariable String orderId, @Valid @RequestBody ScanRequest request) {
        return service.scan(CurrentUser.publicId(), orderId, request);
    }

    @Operation(summary = "3. Pack", description = "Saves the box and final weight, and moves the order to PACKED. Repeat it to "
            + "correct them until the parcel is booked, then create the documents again.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "Validation failed, or lighter than its contents"),
            @ApiResponse(responseCode = "422", description = "PICK_INCOMPLETE")
    })
    @PostMapping("/orders/{orderId}/pack")
    public WarehouseOrderResponse pack(@PathVariable String orderId, @Valid @RequestBody PackRequest request) {
        return service.pack(CurrentUser.publicId(), orderId, request);
    }

    @Operation(summary = "4. Save the FDA Prior Notice number", description = "Needed before shipping food. Enter the "
            + "confirmation number FDA gave for this parcel.")
    @PutMapping("/orders/{orderId}/prior-notice")
    public WarehouseOrderResponse priorNotice(@PathVariable String orderId, @Valid @RequestBody PriorNoticeRequest request) {
        return service.recordPriorNotice(CurrentUser.publicId(), orderId, request);
    }

    @Operation(summary = "5. Book the courier", description = "Use MANUAL after booking with the courier yourself, and enter "
            + "the air waybill number. Repeat it to correct a mistake until the parcel is shipped.")
    @ApiResponse(responseCode = "400", description = "Validation failed or unknown provider")
    @PostMapping("/orders/{orderId}/book")
    public WarehouseOrderResponse book(@PathVariable String orderId, @Valid @RequestBody BookShipmentRequest request) {
        return service.book(CurrentUser.publicId(), orderId, request);
    }

    @Operation(summary = "Cancel the courier booking", description = "Before shipping. For MANUAL bookings, also cancel with "
            + "the courier yourself.")
    @PostMapping("/orders/{orderId}/cancel-booking")
    public WarehouseOrderResponse cancelBooking(@PathVariable String orderId) {
        return service.cancelBooking(CurrentUser.publicId(), orderId);
    }

    @Operation(summary = "6. Create the shipping documents", description = "Commercial invoice and packing list (PDF) for the "
            + "packed parcel. Create them after booking, so that they show the air waybill number. Repeat after a change.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "All documents of the order, newest first"),
            @ApiResponse(responseCode = "422", description = "COMPANY_SETTINGS_INCOMPLETE")
    })
    @PostMapping("/orders/{orderId}/documents")
    public List<DocumentResponse> createDocuments(@PathVariable String orderId) {
        return documentService.createShippingDocuments(orderId);
    }

    @Operation(summary = "List an order's documents")
    @ApiResponse(responseCode = "200", description = "Newest first")
    @GetMapping("/orders/{orderId}/documents")
    public List<DocumentResponse> documents(@PathVariable String orderId) {
        return documentService.list(orderId);
    }

    @Operation(summary = "Download a document to print")
    @ApiResponse(responseCode = "200", description = "PDF", content = @io.swagger.v3.oas.annotations.media.Content(
            mediaType = "application/pdf", schema = @Schema(type = "string", format = "binary")))
    @GetMapping(value = "/documents/{documentId}", produces = {MediaType.APPLICATION_PDF_VALUE, MediaType.APPLICATION_PROBLEM_JSON_VALUE})
    public ResponseEntity<byte[]> download(@PathVariable String documentId) {
        return documentService.download(documentId).toResponse();
    }

    @Operation(summary = "7. Hand over to the courier", description = "Deducts the stock, moves the order to SHIPPED and emails "
            + "the customer. Cannot be undone.")
    @ApiResponse(responseCode = "422", description = "PRIOR_NOTICE_REQUIRED or DOCUMENTS_REQUIRED")
    @PostMapping("/orders/{orderId}/ship")
    public WarehouseOrderResponse ship(@PathVariable String orderId) {
        return service.handOver(CurrentUser.publicId(), orderId);
    }

    @Operation(summary = "Record the courier's bill", description = "What the courier charged us for this parcel, in USD "
            + "or INR, for the shipping cost report. Can be corrected later.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Saved"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "404", description = "Not found"),
            @ApiResponse(responseCode = "409", description = "The shipment was cancelled")
    })
    @PutMapping("/shipments/{shipmentId}/cost")
    public WarehouseOrderResponse shippingCost(@PathVariable String shipmentId,
                                               @Valid @RequestBody ShippingCostRequest request) {
        return service.recordShippingCost(shipmentId, request);
    }

    @Operation(summary = "8. Add a tracking update", description = "For MANUAL shipments. Moves the order too, unless it is a "
            + "replacement parcel. An update older than the latest one only goes into the timeline. Safe to repeat when "
            + "occurredAt is sent.")
    @ApiResponse(responseCode = "400", description = "Validation failed, or the time is not between the handover and now")
    @PostMapping("/shipments/{shipmentId}/tracking")
    public WarehouseOrderResponse track(@PathVariable String shipmentId, @Valid @RequestBody TrackingUpdateRequest request) {
        return service.track(CurrentUser.publicId(), shipmentId, request);
    }
}
