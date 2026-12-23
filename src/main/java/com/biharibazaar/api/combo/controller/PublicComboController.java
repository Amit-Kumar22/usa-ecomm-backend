package com.biharibazaar.api.combo.controller;

import com.biharibazaar.api.cart.controller.CartController;
import com.biharibazaar.api.cart.dto.CartResponse;
import com.biharibazaar.api.cart.service.CartOwner;
import com.biharibazaar.api.combo.dto.ComboResponse;
import com.biharibazaar.api.combo.service.ComboService;
import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.HttpHeaderNames;
import com.biharibazaar.api.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Combos", description = "Buy-together deals. The discount is applied automatically at checkout")
@RestController
@Validated
@RequiredArgsConstructor
public class PublicComboController {

    private final ComboService service;

    @Operation(summary = "List live combos", description = "Public. With product=<slug>, only combos that include that "
            + "product (for a 'Buy together and save' box on the product page).")
    @ApiResponse(responseCode = "200", description = "Combos with today's prices and stock")
    @SecurityRequirements
    @GetMapping(ApiPaths.PUBLIC + "/combos")
    public List<ComboResponse> list(@Parameter(description = "Product slug") @RequestParam(required = false) String product) {
        return service.list(product);
    }

    @Operation(summary = "Get a live combo")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Combo"),
            @ApiResponse(responseCode = "404", description = "Unknown, ended or not available")
    })
    @SecurityRequirements
    @GetMapping(ApiPaths.PUBLIC + "/combos/{slug}")
    public ComboResponse get(@PathVariable String slug) {
        return service.get(slug);
    }

    @Operation(summary = "Add a whole combo to the cart", description = "Public, like adding an item. Adds every item of "
            + "the combo, times sets. Stock and limits are checked for every item first. A guest without a token gets a new "
            + "cart and its "
            + "cartToken.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The cart"),
            @ApiResponse(responseCode = "404", description = "Unknown or ended combo"),
            @ApiResponse(responseCode = "409", description = "INSUFFICIENT_STOCK"),
            @ApiResponse(responseCode = "422", description = "PRODUCT_UNAVAILABLE, MAX_QUANTITY_EXCEEDED or CART_LIMIT_REACHED")
    })
    @PreAuthorize("permitAll()")
    @PostMapping(CartController.BASE_PATH + "/combos/{comboId}")
    public CartResponse addToCart(@Parameter(description = "Guest cart token. Ignored when signed in")
                                  @RequestHeader(name = HttpHeaderNames.CART_TOKEN, required = false) String cartToken,
                                  @PathVariable String comboId,
                                  @Parameter(description = "How many sets", example = "1")
                                  @RequestParam(defaultValue = "1") @Min(1) @Max(10) int sets) {
        return service.addToCart(new CartOwner(CurrentUser.optionalPublicId().orElse(null), cartToken), comboId, sets);
    }
}
