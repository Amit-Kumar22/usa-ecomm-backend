package com.biharibazaar.api.issue.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.issue.domain.IssueStatus;
import com.biharibazaar.api.issue.dto.AdminIssueResponse;
import com.biharibazaar.api.issue.dto.IssueDecisionRequest;
import com.biharibazaar.api.issue.dto.IssueRefundRequest;
import com.biharibazaar.api.issue.service.AdminIssueService;
import com.biharibazaar.api.security.CurrentUser;
import com.biharibazaar.api.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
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

@Tag(name = "Admin: issue reports", description = "ADMIN, SUPER_ADMIN and SUPPORT can read and decide. Decisions are "
        + "final; refunds are limited to what is still refundable on the order.")
@RestController
@RequestMapping(ApiPaths.ADMIN + "/issues")
@PreAuthorize(Role.HAS_ADMIN)
@Validated
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "403", description = "Role not allowed")
})
public class AdminIssueController {

    private final AdminIssueService service;

    @Operation(summary = "List reports", description = "With a status, oldest first; otherwise newest first")
    @ApiResponse(responseCode = "200", description = "Reports")
    @GetMapping
    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    public PageResponse<AdminIssueResponse> list(@RequestParam(required = false) IssueStatus status,
                                                 @RequestParam(defaultValue = "0") @Min(0) int page,
                                                 @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.list(status, page, size);
    }

    @Operation(summary = "Get a report")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The report"),
            @ApiResponse(responseCode = "404", description = "Report not found")
    })
    @GetMapping("/{issueId}")
    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    public AdminIssueResponse get(@PathVariable String issueId) {
        return service.get(issueId);
    }

    @Operation(summary = "Download a customer's photo")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The image", content = @io.swagger.v3.oas.annotations.media.Content(
                    mediaType = "image/*", schema = @Schema(type = "string", format = "binary"))),
            @ApiResponse(responseCode = "404", description = "Report or photo not found")
    })
    @GetMapping("/{issueId}/photos/{photoId}")
    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    public ResponseEntity<byte[]> photo(@PathVariable String issueId, @PathVariable String photoId) {
        return service.photo(issueId, photoId).toResponse();
    }

    @Operation(summary = "Approve a refund", description = "Full or partial, through PayPal. If PayPal refuses it later, the "
            + "order is flagged and admins get an email.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Approved"),
            @ApiResponse(responseCode = "404", description = "Report not found"),
            @ApiResponse(responseCode = "409", description = "ISSUE_ALREADY_DECIDED or ORDER_NOT_REFUNDABLE"),
            @ApiResponse(responseCode = "422", description = "REFUND_LIMIT_EXCEEDED")
    })
    @PostMapping("/{issueId}/refund")
    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    public AdminIssueResponse refund(@PathVariable String issueId, @Valid @RequestBody IssueRefundRequest request) {
        return service.refund(CurrentUser.publicId(), issueId, request);
    }

    @Operation(summary = "Approve a replacement", description = "Holds stock for the reported items. The order appears in the "
            + "warehouse list again, and the new parcel goes through the same steps.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Approved"),
            @ApiResponse(responseCode = "404", description = "Report not found"),
            @ApiResponse(responseCode = "409", description = "ISSUE_ALREADY_DECIDED, INSUFFICIENT_STOCK, or "
                    + "SHIPMENT_STATE_CONFLICT (another parcel is still in the warehouse)")
    })
    @PostMapping("/{issueId}/reship")
    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    public AdminIssueResponse reship(@PathVariable String issueId, @Valid @RequestBody IssueDecisionRequest request) {
        return service.reship(CurrentUser.publicId(), issueId, request.note());
    }

    @Operation(summary = "Approve a size exchange", description = "SIZE_EXCHANGE reports only. Holds stock for the sizes "
            + "the customer asked for; the order appears in the warehouse list again and the new parcel goes through the "
            + "same steps. Its customs value is that of the original item. Say in the note how the first item comes back, "
            + "if at all.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Approved"),
            @ApiResponse(responseCode = "404", description = "Report not found"),
            @ApiResponse(responseCode = "409", description = "ISSUE_ALREADY_DECIDED, ISSUE_NOT_ALLOWED (not a size exchange, "
                    + "or the size is no longer sold), INSUFFICIENT_STOCK, or SHIPMENT_STATE_CONFLICT")
    })
    @PostMapping("/{issueId}/exchange")
    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    public AdminIssueResponse exchange(@PathVariable String issueId, @Valid @RequestBody IssueDecisionRequest request) {
        return service.exchange(CurrentUser.publicId(), issueId, request.note());
    }

    @Operation(summary = "Reject a report", description = "The customer sees the note and can report the items again in time.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Rejected"),
            @ApiResponse(responseCode = "404", description = "Report not found"),
            @ApiResponse(responseCode = "409", description = "ISSUE_ALREADY_DECIDED")
    })
    @PostMapping("/{issueId}/reject")
    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    public AdminIssueResponse reject(@PathVariable String issueId, @Valid @RequestBody IssueDecisionRequest request) {
        return service.reject(CurrentUser.publicId(), issueId, request.note());
    }
}
