package com.biharibazaar.api.order.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.HttpHeaderNames;
import com.biharibazaar.api.order.dto.CheckoutPreviewRequest;
import com.biharibazaar.api.order.dto.CheckoutPreviewResponse;
import com.biharibazaar.api.order.dto.CreateOrderRequest;
import com.biharibazaar.api.order.dto.OrderResponse;
import com.biharibazaar.api.order.service.CheckoutService;
import com.biharibazaar.api.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Checkout", description = "Price the cart and place orders (signed-in users)")
@RestController
@RequestMapping(ApiPaths.V1)
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "400", description = "Validation failed"),
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "404", description = "Unknown address"),
        @ApiResponse(responseCode = "422", description = "CART_EMPTY, CART_NOT_READY (fieldErrors name the items), "
                + "COUPON_NOT_APPLICABLE, SHIPPING_UNAVAILABLE, MIN_ORDER_VALUE_NOT_MET or ORDER_TOO_HEAVY"),
        @ApiResponse(responseCode = "429", description = "Rate limited"),
        @ApiResponse(responseCode = "503", description = "DUTIES_NOT_CONFIGURED")
})
public class CheckoutController {

    private final CheckoutService checkoutService;

    @Operation(summary = "Preview checkout", description = "Full price breakdown with shipping, estimated US duties and sales "
            + "tax, and the delivery estimate. Changes nothing and holds no stock.")
    @ApiResponse(responseCode = "200", description = "Price breakdown")
    @PostMapping("/checkout/preview")
    public CheckoutPreviewResponse preview(@Valid @RequestBody CheckoutPreviewRequest request) {
        return checkoutService.preview(CurrentUser.publicId(), request);
    }

    @Operation(summary = "Place an order", description = "Checks everything again, holds the stock until payment.expiresAt, "
            + "creates the order as PENDING_PAYMENT and empties the cart. If it is not paid in time it expires, and the items "
            + "return to the cart. Use a new Idempotency-Key for each order. Repeating a request with the same key and body "
            + "returns the same order with Idempotent-Replayed: true.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "The new order, or the same order for a repeated request"),
            @ApiResponse(responseCode = "409", description = "CHECKOUT_TOTAL_CHANGED (preview again), INSUFFICIENT_STOCK or "
                    + "TOO_MANY_PENDING_ORDERS"),
            @ApiResponse(responseCode = "422", description = "As for preview, or IDEMPOTENCY_KEY_REUSED")
    })
    @PostMapping("/orders")
    public ResponseEntity<OrderResponse> placeOrder(
            @Parameter(description = "8-128 letters, digits, dashes or underscores; a UUID works well",
                    example = "3f6c1f0e-8d1b-4a57-9b7e-0c8c1d7f2a11")
            @RequestHeader(HttpHeaderNames.IDEMPOTENCY_KEY)
            @Pattern(regexp = "^[A-Za-z0-9_-]{8,128}$", message = "must be 8-128 letters, digits, dashes or underscores")
            String idempotencyKey,
            @Valid @RequestBody CreateOrderRequest request) {
        CheckoutService.PlacedOrder placed = checkoutService.placeOrder(CurrentUser.publicId(), idempotencyKey, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaderNames.IDEMPOTENT_REPLAYED, Boolean.toString(placed.replayed()))
                .body(placed.order());
    }
}
