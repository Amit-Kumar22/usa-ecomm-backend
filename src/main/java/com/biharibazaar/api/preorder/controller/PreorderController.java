package com.biharibazaar.api.preorder.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.preorder.dto.PreorderHoldResponse;
import com.biharibazaar.api.preorder.dto.PublicPreorderResponse;
import com.biharibazaar.api.preorder.service.PreorderService;
import com.biharibazaar.api.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Pre-orders", description = "Pre-order info for product pages, and my pre-ordered items. Pre-order "
        + "items go through the normal cart and checkout")
@RestController
@RequiredArgsConstructor
public class PreorderController {

    private final PreorderService service;

    @Operation(summary = "Pre-order info for a product", description = "One entry per variant with pre-order on. "
            + "When available is true, show Pre-order with shipsOn instead of Out of stock")
    @ApiResponse(responseCode = "200", description = "Empty when the product has no pre-order")
    @GetMapping(ApiPaths.PUBLIC + "/preorders")
    public List<PublicPreorderResponse> forProduct(@RequestParam String product) {
        return service.forProduct(product);
    }

    @Operation(summary = "My pre-ordered items", description = "CONFIRMED: waiting for stock; ALLOCATED: being "
            + "prepared; ACTIVE: not paid yet")
    @ApiResponse(responseCode = "200", description = "Newest first")
    @ApiResponse(responseCode = "401", description = "Not signed in")
    @PreAuthorize("isAuthenticated()")
    @GetMapping(ApiPaths.V1 + "/me/preorders")
    public List<PreorderHoldResponse> mine() {
        return service.mine(CurrentUser.publicId());
    }
}
