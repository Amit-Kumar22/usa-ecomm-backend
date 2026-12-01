package com.biharibazaar.api.order.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.document.service.OrderDocumentService;
import com.biharibazaar.api.order.dto.CancelOrderRequest;
import com.biharibazaar.api.order.dto.OrderDetailResponse;
import com.biharibazaar.api.order.dto.OrderSummaryResponse;
import com.biharibazaar.api.order.service.CustomerOrderService;
import com.biharibazaar.api.order.service.OrderCancellationService;
import com.biharibazaar.api.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Orders", description = "The signed-in user's orders")
@RestController
@RequestMapping(ApiPaths.V1 + "/orders")
@PreAuthorize("isAuthenticated()")
@Validated
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "404", description = "Not your order")
})
public class OrderController {

    private final CustomerOrderService orderService;
    private final OrderCancellationService cancellationService;
    private final OrderDocumentService documentService;

    @Operation(summary = "List my orders", description = "Newest first")
    @ApiResponse(responseCode = "200", description = "Orders")
    @GetMapping
    public PageResponse<OrderSummaryResponse> list(@RequestParam(defaultValue = "0") @Min(0) int page,
                                                   @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return orderService.list(CurrentUser.publicId(), page, size);
    }

    @Operation(summary = "Get an order", description = "With its timeline and tracking links. status says where the order is, "
            + "and paymentStatus how much was paid or refunded.")
    @ApiResponse(responseCode = "200", description = "The order")
    @GetMapping("/{orderId}")
    public OrderDetailResponse get(@PathVariable String orderId) {
        return orderService.get(CurrentUser.publicId(), orderId);
    }

    @Operation(summary = "Cancel an order", description = "Possible until it is packed; see cancellable. A payment is refunded "
            + "in full automatically. Repeating it does nothing.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The cancelled order"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "409", description = "ORDER_NOT_CANCELLABLE, or PAYMENT_IN_PROGRESS (try again soon)")
    })
    @PostMapping("/{orderId}/cancel")
    public OrderDetailResponse cancel(@PathVariable String orderId, @Valid @RequestBody CancelOrderRequest request) {
        cancellationService.cancelByCustomer(CurrentUser.publicId(), orderId, request.reason());
        return orderService.get(CurrentUser.publicId(), orderId);
    }

    @Operation(summary = "Download the invoice", description = "Available once the payment is confirmed; see invoiceAvailable. "
            + "Send the access token, so fetch the file instead of linking to it.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "PDF", content = @io.swagger.v3.oas.annotations.media.Content(
                    mediaType = "application/pdf", schema = @Schema(type = "string", format = "binary"))),
            @ApiResponse(responseCode = "422", description = "Not paid, or COMPANY_SETTINGS_INCOMPLETE")
    })
    @GetMapping(value = "/{orderId}/invoice", produces = {MediaType.APPLICATION_PDF_VALUE, MediaType.APPLICATION_PROBLEM_JSON_VALUE})
    public ResponseEntity<byte[]> invoice(@PathVariable String orderId) {
        return documentService.customerInvoice(orderService.requireOwn(CurrentUser.publicId(), orderId)).toResponse();
    }
}
