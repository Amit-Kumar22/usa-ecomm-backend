package com.biharibazaar.api.returns.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.returns.domain.ReturnStatus;
import com.biharibazaar.api.returns.dto.ReturnDecisionRequest;
import com.biharibazaar.api.returns.dto.ReturnRefundRequest;
import com.biharibazaar.api.returns.dto.ReturnResponse;
import com.biharibazaar.api.returns.dto.ReturnSettingsRequest;
import com.biharibazaar.api.returns.dto.ReturnSettingsResponse;
import com.biharibazaar.api.returns.service.ReturnService;
import com.biharibazaar.api.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "Admin: returns", description = "Return rules and requests: approve, add a return label, receive, refund. "
        + "Settings and refunds: ADMIN and SUPER_ADMIN; other steps: also SUPPORT.")
@RestController
@Validated
@RequestMapping(ApiPaths.ADMIN + "/returns")
@PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not signed in"),
        @ApiResponse(responseCode = "403", description = "Wrong role")
})
public class AdminReturnController {

    private final ReturnService service;

    @Operation(summary = "Return settings")
    @ApiResponse(responseCode = "200", description = "The rules")
    @GetMapping("/settings")
    public ReturnSettingsResponse settings() {
        return service.settings();
    }

    @Operation(summary = "Change return settings", description = "Send every field. Fees apply to new requests")
    @ApiResponse(responseCode = "200", description = "Saved")
    @ApiResponse(responseCode = "400", description = "Invalid value")
    @PutMapping("/settings")
    public ReturnSettingsResponse updateSettings(@Valid @RequestBody ReturnSettingsRequest request) {
        return service.updateSettings(request);
    }

    @Operation(summary = "Returns", description = "Newest first; filter by status")
    @ApiResponse(responseCode = "200", description = "A page of returns")
    @GetMapping
    public PageResponse<ReturnResponse> list(@RequestParam(required = false) ReturnStatus status,
                                             @RequestParam(defaultValue = "0") @Min(0) int page,
                                             @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.list(status, page, size);
    }

    @Operation(summary = "One return")
    @ApiResponse(responseCode = "200", description = "The return")
    @ApiResponse(responseCode = "404", description = "Not found")
    @GetMapping("/{returnId}")
    public ReturnResponse get(@PathVariable String returnId) {
        return service.get(returnId);
    }

    @Operation(summary = "Approve a return", description = "The customer is told; add a label next")
    @ApiResponse(responseCode = "200", description = "Approved")
    @ApiResponse(responseCode = "409", description = "Not a new request")
    @PostMapping("/{returnId}/approve")
    public ReturnResponse approve(@PathVariable String returnId, @Valid @RequestBody(required = false)
                                  ReturnDecisionRequest request) {
        return service.approve(returnId, request == null ? null : request.note());
    }

    @Operation(summary = "Reject a return", description = "Say why in note")
    @ApiResponse(responseCode = "200", description = "Rejected")
    @ApiResponse(responseCode = "409", description = "Too late to reject")
    @PostMapping("/{returnId}/reject")
    public ReturnResponse reject(@PathVariable String returnId, @Valid @RequestBody ReturnDecisionRequest request) {
        return service.reject(returnId, request.note());
    }

    @Operation(summary = "Add or replace the return label", description = "Multipart: file (PDF, JPEG, PNG or WebP, "
            + "up to 5 MB, optional), carrier and trackingNumber. The customer downloads it from their return")
    @ApiResponse(responseCode = "200", description = "Saved")
    @ApiResponse(responseCode = "400", description = "Wrong file type or too large")
    @ApiResponse(responseCode = "409", description = "The return is not approved")
    @PostMapping(value = "/{returnId}/label", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ReturnResponse label(@PathVariable String returnId,
                                @RequestPart(value = "file", required = false) MultipartFile file,
                                @RequestParam(required = false) @Size(max = 60) String carrier,
                                @RequestParam(required = false) @Size(max = 80) String trackingNumber) {
        return service.addLabel(returnId, file, carrier, trackingNumber);
    }

    @Operation(summary = "Download the return label")
    @ApiResponse(responseCode = "200", description = "The file")
    @ApiResponse(responseCode = "404", description = "No label")
    @GetMapping("/{returnId}/label")
    public ResponseEntity<byte[]> downloadLabel(@PathVariable String returnId) {
        return service.staffLabel(returnId).toResponse();
    }

    @Operation(summary = "The items arrived", description = "Check them, then refund. Restock them with an inventory "
            + "adjustment if they can be sold again")
    @ApiResponse(responseCode = "200", description = "Received")
    @ApiResponse(responseCode = "409", description = "The return is not approved")
    @PostMapping("/{returnId}/receive")
    public ReturnResponse receive(@PathVariable String returnId, @Valid @RequestBody(required = false)
                                  ReturnDecisionRequest request) {
        return service.receive(returnId, request == null ? null : request.note());
    }

    @Operation(summary = "Refund a received return", description = "To PayPal or store credit, as the customer chose. "
            + "amount defaults to expectedRefund")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Refunded"),
            @ApiResponse(responseCode = "409", description = "Not received yet"),
            @ApiResponse(responseCode = "422", description = "More than can be refunded")
    })
    @PreAuthorize(Role.HAS_ADMIN)
    @PostMapping("/{returnId}/refund")
    public ReturnResponse refund(@PathVariable String returnId, @Valid @RequestBody ReturnRefundRequest request) {
        return service.refund(returnId, request);
    }
}
