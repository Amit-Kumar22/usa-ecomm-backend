package com.biharibazaar.api.payment.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.HttpHeaderNames;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.payment.dto.AdminPaymentFilter;
import com.biharibazaar.api.payment.dto.AdminPaymentResponse;
import com.biharibazaar.api.payment.dto.RefundRequest;
import com.biharibazaar.api.payment.dto.RefundResponse;
import com.biharibazaar.api.payment.service.AdminPaymentService;
import com.biharibazaar.api.payment.service.RefundService;
import com.biharibazaar.api.security.CurrentUser;
import com.biharibazaar.api.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Admin: payments", description = "Roles: ADMIN, SUPER_ADMIN")
@RestController
@RequestMapping(ApiPaths.ADMIN)
@PreAuthorize(Role.HAS_ADMIN)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "403", description = "Requires ADMIN or SUPER_ADMIN")
})
public class AdminPaymentController {

    private final AdminPaymentService paymentService;
    private final RefundService refundService;

    @Operation(summary = "Search payments", description = "With their refunds. Sort: createdAt, updatedAt, capturedAt, "
            + "amountMinor. orderReviewReason shows which orders need attention.")
    @ApiResponse(responseCode = "200", description = "Payments")
    @GetMapping("/payments")
    public PageResponse<AdminPaymentResponse> search(
            @ParameterObject @Valid AdminPaymentFilter filter,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return paymentService.search(filter, pageable);
    }

    @Operation(summary = "Refund an order", description = "Full (leave out amount) or partial, through PayPal. A full refund "
            + "returns stock that has not been shipped; a partial refund does not change stock. Use a new Idempotency-Key "
            + "for each refund. If the status is PENDING, do not refund again: it is updated automatically.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "The refund (the same one for a repeated key)"),
            @ApiResponse(responseCode = "400", description = "Validation failed, or paymentId is needed"),
            @ApiResponse(responseCode = "404", description = "Order not found"),
            @ApiResponse(responseCode = "409", description = "ORDER_NOT_REFUNDABLE, or nothing is left to refund"),
            @ApiResponse(responseCode = "422", description = "REFUND_LIMIT_EXCEEDED, REFUND_REJECTED or IDEMPOTENCY_KEY_REUSED"),
            @ApiResponse(responseCode = "503", description = "PAYMENTS_NOT_CONFIGURED")
    })
    @PostMapping("/orders/{orderId}/refunds")
    @ResponseStatus(HttpStatus.CREATED)
    public RefundResponse refund(
            @PathVariable String orderId,
            @Parameter(example = "c0a8f1de-3c0f-4f43-8e3c-6b8a6c0f5a10")
            @RequestHeader(HttpHeaderNames.IDEMPOTENCY_KEY)
            @Pattern(regexp = "^[A-Za-z0-9_-]{8,128}$", message = "must be 8-128 letters, digits, dashes or underscores")
            String idempotencyKey,
            @Valid @RequestBody RefundRequest request) {
        return refundService.refund(CurrentUser.publicId(), orderId, idempotencyKey, request);
    }
}
