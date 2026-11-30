package com.biharibazaar.api.cart.controller;

import com.biharibazaar.api.cart.dto.WishlistItemResponse;
import com.biharibazaar.api.cart.service.WishlistService;
import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Wishlist", description = "Products the signed-in user saved for later")
@RestController
@RequestMapping(ApiPaths.V1 + "/me/wishlist")
@PreAuthorize("isAuthenticated()")
@Validated
@RequiredArgsConstructor
@ApiResponses(@ApiResponse(responseCode = "401", description = "Not authenticated"))
public class WishlistController {

    private final WishlistService wishlistService;

    @Operation(summary = "List my wishlist", description = "Newest first. Deleted products are left out.")
    @ApiResponse(responseCode = "200", description = "Wishlist page")
    @GetMapping
    public PageResponse<WishlistItemResponse> list(@RequestParam(defaultValue = "0") @Min(0) int page,
                                                   @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return wishlistService.list(CurrentUser.publicId(), page, size);
    }

    @Operation(summary = "Add a product to my wishlist", description = "Does nothing when it is already there.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "In the wishlist"),
            @ApiResponse(responseCode = "404", description = "Unknown or hidden product"),
            @ApiResponse(responseCode = "422", description = "WISHLIST_LIMIT_REACHED")
    })
    @PutMapping("/{productId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void add(@PathVariable String productId) {
        wishlistService.add(CurrentUser.publicId(), productId);
    }

    @Operation(summary = "Remove a product from my wishlist", description = "Does nothing when it is not there.")
    @ApiResponse(responseCode = "204", description = "Not in the wishlist")
    @DeleteMapping("/{productId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable String productId) {
        wishlistService.remove(CurrentUser.publicId(), productId);
    }
}
