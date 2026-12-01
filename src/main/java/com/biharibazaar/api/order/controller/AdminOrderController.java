package com.biharibazaar.api.order.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.order.dto.AdminOrderFilter;
import com.biharibazaar.api.order.dto.AdminOrderResponse;
import com.biharibazaar.api.order.dto.AdminOrderSummaryResponse;
import com.biharibazaar.api.order.dto.OrderNoteRequest;
import com.biharibazaar.api.order.dto.OrderReasonRequest;
import com.biharibazaar.api.order.dto.StatusOverrideRequest;
import com.biharibazaar.api.order.service.AdminOrderService;
import com.biharibazaar.api.order.service.OrderCancellationService;
import com.biharibazaar.api.security.CurrentUser;
import com.biharibazaar.api.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;

@Tag(name = "Admin: orders", description = "SUPPORT can search, read and add notes. The rest needs ADMIN or SUPER_ADMIN, and "
        + "forcing a status needs SUPER_ADMIN.")
@RestController
@RequestMapping(ApiPaths.ADMIN + "/orders")
@PreAuthorize(Role.HAS_ADMIN)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "403", description = "Role not allowed")
})
public class AdminOrderController {

    private final AdminOrderService orderService;
    private final OrderCancellationService cancellationService;
    private final Clock clock;

    @Operation(summary = "Search orders", description = "Sort: createdAt, updatedAt, totalMinor, orderNumber")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Orders"),
            @ApiResponse(responseCode = "400", description = "Invalid filter or sort")
    })
    @GetMapping
    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    public PageResponse<AdminOrderSummaryResponse> search(
            @ParameterObject @Valid AdminOrderFilter filter,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return orderService.search(filter, pageable);
    }

    @Operation(summary = "Export orders as CSV", description = "With the same filters as the search. At most 10,000 orders.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "CSV file", content = @io.swagger.v3.oas.annotations.media.Content(
                    mediaType = "text/csv", schema = @Schema(type = "string", format = "binary"))),
            @ApiResponse(responseCode = "400", description = "Invalid filter or too many orders")
    })
    @GetMapping(value = "/export", produces = {"text/csv", MediaType.APPLICATION_PROBLEM_JSON_VALUE})
    public ResponseEntity<byte[]> export(@ParameterObject @Valid AdminOrderFilter filter) {
        byte[] csv = orderService.exportCsv(filter);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "text/csv;charset=UTF-8")
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("orders-" + LocalDate.now(clock.withZone(ZoneOffset.UTC)) + ".csv").build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(csv);
    }

    @Operation(summary = "Get an order", description = "With its full history, internal notes and parcels")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The order"),
            @ApiResponse(responseCode = "404", description = "Order not found")
    })
    @GetMapping("/{orderId}")
    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    public AdminOrderResponse get(@PathVariable String orderId) {
        return orderService.get(orderId);
    }

    @Operation(summary = "Put an order on hold", description = "The warehouse cannot work on it until it is resumed.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The order"),
            @ApiResponse(responseCode = "404", description = "Order not found"),
            @ApiResponse(responseCode = "409", description = "INVALID_ORDER_TRANSITION: it is not PAID, PROCESSING or PACKED")
    })
    @PostMapping("/{orderId}/hold")
    public AdminOrderResponse hold(@PathVariable String orderId, @Valid @RequestBody OrderReasonRequest request) {
        return orderService.hold(CurrentUser.publicId(), orderId, request.reason());
    }

    @Operation(summary = "Resume an order on hold", description = "It continues where it was (heldFrom).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The order"),
            @ApiResponse(responseCode = "404", description = "Order not found"),
            @ApiResponse(responseCode = "409", description = "INVALID_ORDER_TRANSITION: not on hold, or heldFrom is empty")
    })
    @PostMapping("/{orderId}/resume")
    public AdminOrderResponse resume(@PathVariable String orderId, @Valid @RequestBody OrderReasonRequest request) {
        return orderService.resume(CurrentUser.publicId(), orderId, request.reason());
    }

    @Operation(summary = "Cancel an order", description = "Any order that has not been shipped. Returns the stock and refunds "
            + "everything that was paid. Repeating it does nothing.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The order"),
            @ApiResponse(responseCode = "404", description = "Order not found"),
            @ApiResponse(responseCode = "409", description = "ORDER_NOT_CANCELLABLE or PAYMENT_IN_PROGRESS")
    })
    @PostMapping("/{orderId}/cancel")
    public AdminOrderResponse cancel(@PathVariable String orderId, @Valid @RequestBody OrderReasonRequest request) {
        cancellationService.cancelByStaff(CurrentUser.publicId(), orderId, request.reason());
        return orderService.get(orderId);
    }

    @Operation(summary = "Add an internal note", description = "Customers never see it.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The order"),
            @ApiResponse(responseCode = "404", description = "Order not found")
    })
    @PostMapping("/{orderId}/notes")
    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    public AdminOrderResponse addNote(@PathVariable String orderId, @Valid @RequestBody OrderNoteRequest request) {
        return orderService.addNote(CurrentUser.publicId(), orderId, request.note());
    }

    @Operation(summary = "Force an order's status", description = "SUPER_ADMIN only, to correct a mistake. Moves no stock or "
            + "money and sends no emails. Before shipping, only PAID, PROCESSING, PACKED and ON_HOLD are possible; after "
            + "shipping, only shipped statuses, and the parcel changes too.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The order"),
            @ApiResponse(responseCode = "404", description = "Order not found"),
            @ApiResponse(responseCode = "409", description = "INVALID_ORDER_TRANSITION")
    })
    @PostMapping("/{orderId}/status-override")
    @PreAuthorize(Role.HAS_SUPER_ADMIN)
    public AdminOrderResponse override(@PathVariable String orderId, @Valid @RequestBody StatusOverrideRequest request) {
        return orderService.override(CurrentUser.publicId(), orderId, request);
    }
}
