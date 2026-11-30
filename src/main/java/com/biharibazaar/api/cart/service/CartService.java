package com.biharibazaar.api.cart.service;

import com.biharibazaar.api.cart.dto.AddCartItemRequest;
import com.biharibazaar.api.cart.dto.CartResponse;

public interface CartService {

    CartResponse get(CartOwner owner);

    CartResponse addItem(CartOwner owner, AddCartItemRequest request);

    CartResponse updateItem(CartOwner owner, String variantPublicId, int quantity);

    CartResponse removeItem(CartOwner owner, String variantPublicId);

    CartResponse clear(CartOwner owner);

    /**
     * Records the current prices as accepted, which clears PRICE_CHANGED.
     */
    CartResponse acceptPrices(CartOwner owner);

    /**
     * Moves the guest cart into the user's cart and deletes it. Does nothing for an unknown token, so it
     * is safe to repeat.
     */
    CartResponse merge(String userPublicId, String guestToken);

    /**
     * Deletes idle guest carts and returns how many were deleted.
     */
    int purgeIdleGuestCarts();
}
