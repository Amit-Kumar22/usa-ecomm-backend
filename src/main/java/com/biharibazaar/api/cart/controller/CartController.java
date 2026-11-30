package com.biharibazaar.api.cart.controller;

import com.biharibazaar.api.cart.dto.AddCartItemRequest;
import com.biharibazaar.api.cart.dto.CartResponse;
import com.biharibazaar.api.cart.dto.UpdateCartItemRequest;
import com.biharibazaar.api.cart.service.CartOwner;
import com.biharibazaar.api.cart.service.CartService;
import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.HttpHeaderNames;
import com.biharibazaar.api.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Cart", description = "Works signed in, or as a guest with the X-Cart-Token header. Prices and stock are "
        + "checked again on every read.")
@RestController
@RequestMapping(CartController.BASE_PATH)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "200", description = "The cart after the request"),
        @ApiResponse(responseCode = "401", description = "An access token was sent but is invalid or expired"),
        @ApiResponse(responseCode = "429", description = "Rate limited")
})
public class CartController {

    public static final String BASE_PATH = ApiPaths.V1 + "/cart";
    private static final String TOKEN_HELP = "Guest cart token. Ignored when signed in, except by /cart/merge";

    private final CartService cartService;

    @Operation(summary = "Get the cart", description = "Public. Each line lists its issues: PRICE_CHANGED, UNAVAILABLE, "
            + "OUT_OF_STOCK, INSUFFICIENT_STOCK or MAX_QUANTITY_EXCEEDED. An unknown token returns an empty cart.")
    @PreAuthorize("permitAll()")
    @GetMapping
    public CartResponse get(@Parameter(description = TOKEN_HELP)
                            @RequestHeader(name = HttpHeaderNames.CART_TOKEN, required = false) String cartToken) {
        return cartService.get(owner(cartToken));
    }

    @Operation(summary = "Add an item", description = "Public. For a guest without a valid token, a new cart is created and "
            + "its cartToken is returned: store it and send it as X-Cart-Token.")
    @ApiResponses({
            @ApiResponse(responseCode = "404", description = "Unknown variant"),
            @ApiResponse(responseCode = "409", description = "INSUFFICIENT_STOCK"),
            @ApiResponse(responseCode = "422", description = "MAX_QUANTITY_EXCEEDED, PRODUCT_UNAVAILABLE or CART_LIMIT_REACHED")
    })
    @PreAuthorize("permitAll()")
    @PostMapping("/items")
    public CartResponse addItem(@Parameter(description = TOKEN_HELP)
                                @RequestHeader(name = HttpHeaderNames.CART_TOKEN, required = false) String cartToken,
                                @Valid @RequestBody AddCartItemRequest request) {
        return cartService.addItem(owner(cartToken), request);
    }

    @Operation(summary = "Change an item's quantity", description = "Public. Also accepts the item's current price.")
    @ApiResponses({
            @ApiResponse(responseCode = "404", description = "Not in the cart"),
            @ApiResponse(responseCode = "409", description = "INSUFFICIENT_STOCK"),
            @ApiResponse(responseCode = "422", description = "MAX_QUANTITY_EXCEEDED or PRODUCT_UNAVAILABLE")
    })
    @PreAuthorize("permitAll()")
    @PutMapping("/items/{variantId}")
    public CartResponse updateItem(@Parameter(description = TOKEN_HELP)
                                   @RequestHeader(name = HttpHeaderNames.CART_TOKEN, required = false) String cartToken,
                                   @PathVariable String variantId, @Valid @RequestBody UpdateCartItemRequest request) {
        return cartService.updateItem(owner(cartToken), variantId, request.quantity());
    }

    @Operation(summary = "Remove an item", description = "Public")
    @ApiResponse(responseCode = "404", description = "Not in the cart")
    @PreAuthorize("permitAll()")
    @DeleteMapping("/items/{variantId}")
    public CartResponse removeItem(@Parameter(description = TOKEN_HELP)
                                   @RequestHeader(name = HttpHeaderNames.CART_TOKEN, required = false) String cartToken,
                                   @PathVariable String variantId) {
        return cartService.removeItem(owner(cartToken), variantId);
    }

    @Operation(summary = "Empty the cart", description = "Public")
    @PreAuthorize("permitAll()")
    @DeleteMapping
    public CartResponse clear(@Parameter(description = TOKEN_HELP)
                              @RequestHeader(name = HttpHeaderNames.CART_TOKEN, required = false) String cartToken) {
        return cartService.clear(owner(cartToken));
    }

    @Operation(summary = "Accept changed prices", description = "Public. Clears the PRICE_CHANGED flags.")
    @PreAuthorize("permitAll()")
    @PostMapping("/accept-prices")
    public CartResponse acceptPrices(@Parameter(description = TOKEN_HELP)
                                     @RequestHeader(name = HttpHeaderNames.CART_TOKEN, required = false) String cartToken) {
        return cartService.acceptPrices(owner(cartToken));
    }

    @Operation(summary = "Merge a guest cart into my cart", description = "Signed-in users. This happens automatically when "
            + "X-Cart-Token is sent to login, Google sign-in or verify-email; use it only to retry. Quantities are added up "
            + "to each product's limit. Safe to repeat.")
    @PreAuthorize("isAuthenticated()")
    @PostMapping("/merge")
    public CartResponse merge(@RequestHeader(name = HttpHeaderNames.CART_TOKEN) String cartToken) {
        return cartService.merge(CurrentUser.publicId(), cartToken);
    }

    private static CartOwner owner(String cartToken) {
        return new CartOwner(CurrentUser.optionalPublicId().orElse(null), cartToken);
    }
}
