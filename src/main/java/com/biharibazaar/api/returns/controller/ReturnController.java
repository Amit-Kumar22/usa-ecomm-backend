package com.biharibazaar.api.returns.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.returns.dto.CreateReturnRequest;
import com.biharibazaar.api.returns.dto.ReturnEligibilityResponse;
import com.biharibazaar.api.returns.dto.ReturnResponse;
import com.biharibazaar.api.returns.dto.ReturnSettingsResponse;
import com.biharibazaar.api.returns.dto.ReturnShippedRequest;
import com.biharibazaar.api.returns.service.ReturnService;
import com.biharibazaar.api.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Returns", description = "Send delivered items back for a refund (PayPal or store credit). For damaged, "
        + "wrong or missing items, or another size, report an issue instead")
@RestController
@Validated
@RequiredArgsConstructor
public class ReturnController {

    private final ReturnService service;

    @Operation(summary = "Return rules", description = "Window, fees and what can be returned")
    @ApiResponse(responseCode = "200", description = "The rules; enabled false means returns are off")
    @GetMapping(ApiPaths.PUBLIC + "/returns/policy")
    public ReturnSettingsResponse policy() {
        return service.settings();
    }

    @Operation(summary = "Can this order be returned?", description = "Per item: returnable and how many units")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Eligibility"),
            @ApiResponse(responseCode = "401", description = "Not signed in"),
            @ApiResponse(responseCode = "404", description = "Not my order")
    })
    @PreAuthorize("isAuthenticated()")
    @GetMapping(ApiPaths.V1 + "/me/returns/eligibility")
    public ReturnEligibilityResponse eligibility(@RequestParam String orderId) {
        return service.eligibility(CurrentUser.publicId(), orderId);
    }

    @Operation(summary = "Ask to return items")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Requested; wait for approval"),
            @ApiResponse(responseCode = "400", description = "Unknown item, too many units, or store credit not offered"),
            @ApiResponse(responseCode = "401", description = "Not signed in"),
            @ApiResponse(responseCode = "404", description = "Not my order"),
            @ApiResponse(responseCode = "422", description = "Returns are off, not delivered, or the window closed")
    })
    @PreAuthorize("isAuthenticated()")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping(ApiPaths.V1 + "/me/returns")
    public ReturnResponse create(@Valid @RequestBody CreateReturnRequest request) {
        return service.create(CurrentUser.publicId(), request);
    }

    @Operation(summary = "My returns", description = "Newest first")
    @ApiResponse(responseCode = "200", description = "A page of returns")
    @ApiResponse(responseCode = "401", description = "Not signed in")
    @PreAuthorize("isAuthenticated()")
    @GetMapping(ApiPaths.V1 + "/me/returns")
    public PageResponse<ReturnResponse> mine(@RequestParam(defaultValue = "0") @Min(0) int page,
                                             @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.mine(CurrentUser.publicId(), page, size);
    }

    @Operation(summary = "One of my returns")
    @ApiResponse(responseCode = "200", description = "The return")
    @ApiResponse(responseCode = "404", description = "Not found")
    @PreAuthorize("isAuthenticated()")
    @GetMapping(ApiPaths.V1 + "/me/returns/{returnId}")
    public ReturnResponse get(@PathVariable String returnId) {
        return service.myReturn(CurrentUser.publicId(), returnId);
    }

    @Operation(summary = "Cancel my return", description = "Before the items are sent back")
    @ApiResponse(responseCode = "200", description = "Cancelled")
    @ApiResponse(responseCode = "409", description = "Too late to cancel")
    @PreAuthorize("isAuthenticated()")
    @PostMapping(ApiPaths.V1 + "/me/returns/{returnId}/cancel")
    public ReturnResponse cancel(@PathVariable String returnId) {
        return service.cancel(CurrentUser.publicId(), returnId);
    }

    @Operation(summary = "I sent the items back", description = "Optional carrier and tracking number")
    @ApiResponse(responseCode = "200", description = "Saved")
    @ApiResponse(responseCode = "409", description = "The return is not approved")
    @PreAuthorize("isAuthenticated()")
    @PostMapping(ApiPaths.V1 + "/me/returns/{returnId}/shipped")
    public ReturnResponse shipped(@PathVariable String returnId, @Valid @RequestBody ReturnShippedRequest request) {
        return service.shipped(CurrentUser.publicId(), returnId, request.carrier(), request.trackingNumber());
    }

    @Operation(summary = "Download my return label", description = "PDF or image; when hasLabel is true")
    @ApiResponse(responseCode = "200", description = "The file")
    @ApiResponse(responseCode = "404", description = "No label yet")
    @PreAuthorize("isAuthenticated()")
    @GetMapping(ApiPaths.V1 + "/me/returns/{returnId}/label")
    public ResponseEntity<byte[]> label(@PathVariable String returnId) {
        return service.myLabel(CurrentUser.publicId(), returnId).toResponse();
    }
}
