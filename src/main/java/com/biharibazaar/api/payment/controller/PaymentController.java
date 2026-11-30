package com.biharibazaar.api.payment.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.HttpHeaderNames;
import com.biharibazaar.api.payment.dto.CreatePaymentRequest;
import com.biharibazaar.api.payment.dto.PayPalOrderRequest;
import com.biharibazaar.api.payment.dto.PaymentResponse;
import com.biharibazaar.api.payment.dto.PaymentStatusResponse;
import com.biharibazaar.api.payment.service.PaymentService;
import com.biharibazaar.api.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Payments", description = "Pay for an order with PayPal. Only the server decides when an order is PAID.")
@RestController
@RequestMapping(ApiPaths.V1 + "/orders/{orderId}")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "404", description = "Not your order, or it has no such payment"),
        @ApiResponse(responseCode = "429", description = "Rate limited")
})
public class PaymentController {

    private final PaymentService paymentService;

    @Operation(summary = "Start a PayPal payment", description = "Web: call this from the PayPal button's createOrder and "
            + "return paypalOrderId. Android: open approveUrl in an in-app browser. Use a new Idempotency-Key for each "
            + "attempt; a new attempt replaces the earlier one. After a 503, try again with the same key.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The payment (the same one for a repeated key)"),
            @ApiResponse(responseCode = "400", description = "Missing or invalid Idempotency-Key or platform"),
            @ApiResponse(responseCode = "409", description = "ORDER_NOT_PAYABLE or PAYMENT_IN_PROGRESS"),
            @ApiResponse(responseCode = "422", description = "IDEMPOTENCY_KEY_REUSED"),
            @ApiResponse(responseCode = "502", description = "PAYMENT_REJECTED"),
            @ApiResponse(responseCode = "503", description = "PAYMENT_GATEWAY_UNAVAILABLE or PAYMENTS_NOT_CONFIGURED")
    })
    @PostMapping("/paypal/create")
    public PaymentResponse create(
            @PathVariable String orderId,
            @Parameter(description = "8-128 letters, digits, dashes or underscores; a UUID works well",
                    example = "7b0e2c52-5a52-4a7e-9d8e-1f6f0f1c2a33")
            @RequestHeader(HttpHeaderNames.IDEMPOTENCY_KEY)
            @Pattern(regexp = "^[A-Za-z0-9_-]{8,128}$", message = "must be 8-128 letters, digits, dashes or underscores")
            String idempotencyKey,
            @Valid @RequestBody CreatePaymentRequest request) {
        return paymentService.create(CurrentUser.publicId(), orderId, idempotencyKey, request.platform());
    }

    @Operation(summary = "Capture an approved payment", description = "Call it from onApprove, or when the app is opened by "
            + "the return link. The server checks the amount, currency and order with PayPal. Safe to repeat. Show success "
            + "only when orderStatus is PAID; while confirming is true, or orderStatus is PAYMENT_PENDING_REVIEW, keep "
            + "checking payment-status.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The current state"),
            @ApiResponse(responseCode = "409", description = "PAYMENT_NOT_APPROVED or ORDER_NOT_PAYABLE"),
            @ApiResponse(responseCode = "422", description = "PAYMENT_DECLINED: start a new payment"),
            @ApiResponse(responseCode = "503", description = "PAYMENTS_NOT_CONFIGURED")
    })
    @PostMapping("/paypal/capture")
    public PaymentStatusResponse capture(@PathVariable String orderId,
                                         @Valid @RequestBody(required = false) PayPalOrderRequest request) {
        return paymentService.capture(CurrentUser.publicId(), orderId, request == null ? null : request.paypalOrderId());
    }

    @Operation(summary = "Cancel a payment", description = "Call it when the customer cancels in PayPal. The order can still "
            + "be paid with a new payment until payableUntil. Safe to repeat.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The current state"),
            @ApiResponse(responseCode = "409", description = "PAYMENT_IN_PROGRESS: it is already being captured")
    })
    @PostMapping("/paypal/cancel")
    public PaymentStatusResponse cancel(@PathVariable String orderId,
                                        @Valid @RequestBody(required = false) PayPalOrderRequest request) {
        return paymentService.cancel(CurrentUser.publicId(), orderId, request == null ? null : request.paypalOrderId());
    }

    @Operation(summary = "Get the payment status")
    @ApiResponse(responseCode = "200", description = "The current state")
    @GetMapping("/payment-status")
    public PaymentStatusResponse status(@PathVariable String orderId) {
        return paymentService.status(CurrentUser.publicId(), orderId);
    }
}
