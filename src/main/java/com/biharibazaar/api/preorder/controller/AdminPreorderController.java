package com.biharibazaar.api.preorder.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.preorder.domain.PreorderHoldStatus;
import com.biharibazaar.api.preorder.dto.PreorderAllocationResponse;
import com.biharibazaar.api.preorder.dto.PreorderHoldResponse;
import com.biharibazaar.api.preorder.dto.PreorderSettingsRequest;
import com.biharibazaar.api.preorder.dto.PreorderVariantResponse;
import com.biharibazaar.api.preorder.service.PreorderService;
import com.biharibazaar.api.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Admin: pre-orders", description = "Sell a variant before stock arrives. Pre-order works only while the "
        + "variant has no stock. Paid pre-orders get stock automatically every 15 minutes once it is received, or "
        + "with allocate. Until then the order cannot be packed. Changes: ADMIN and SUPER_ADMIN; viewing: also SUPPORT.")
@RestController
@RequestMapping(ApiPaths.ADMIN + "/preorders")
@PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not signed in"),
        @ApiResponse(responseCode = "403", description = "Wrong role")
})
public class AdminPreorderController {

    private final PreorderService service;

    @Operation(summary = "Variants with pre-order settings")
    @ApiResponse(responseCode = "200", description = "The variants")
    @GetMapping("/variants")
    public List<PreorderVariantResponse> variants() {
        return service.variants();
    }

    @Operation(summary = "Set pre-order for a variant", description = "Send every field. Lowering maxQuantity does "
            + "not cancel orders already placed")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Saved"),
            @ApiResponse(responseCode = "400", description = "Invalid value"),
            @ApiResponse(responseCode = "404", description = "Unknown variant")
    })
    @PutMapping("/variants/{variantId}")
    public PreorderVariantResponse update(@PathVariable String variantId,
                                          @Valid @RequestBody PreorderSettingsRequest request) {
        return service.update(variantId, request);
    }

    @Operation(summary = "Pre-ordered units", description = "status CONFIRMED (default): paid and waiting for stock; "
            + "ALLOCATED: stock set aside; ACTIVE: not paid yet; RELEASED: cancelled or expired")
    @ApiResponse(responseCode = "200", description = "Up to 500, oldest first")
    @GetMapping("/orders")
    public List<PreorderHoldResponse> holds(@RequestParam(required = false) PreorderHoldStatus status) {
        return service.holds(status);
    }

    @Operation(summary = "Give received stock to waiting pre-orders now", description = "Oldest first; an order gets "
            + "all its units or waits")
    @ApiResponse(responseCode = "200", description = "How many orders got stock")
    @PostMapping("/allocate")
    public PreorderAllocationResponse allocate() {
        return service.allocateNow();
    }
}
