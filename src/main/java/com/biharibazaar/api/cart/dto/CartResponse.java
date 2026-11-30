package com.biharibazaar.api.cart.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(name = "Cart")
public record CartResponse(
        @Schema(description = "Guests only. Store it and send it as X-Cart-Token; null for signed-in users and empty new carts",
                example = "8d0f3c1e-52c5-4b8c-a6a1-0d7b7c3f9e11") String cartToken,
        List<CartItemResponse> items,
        @Schema(description = "Total units", example = "3") int itemCount,
        @Schema(description = "Current prices; unavailable lines are not counted") MoneyResponse subtotal,
        @Schema(description = "False when the cart is empty or a line has a blocking issue") boolean readyForCheckout
) {
}
