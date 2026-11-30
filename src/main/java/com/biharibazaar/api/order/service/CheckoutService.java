package com.biharibazaar.api.order.service;

import com.biharibazaar.api.order.dto.CheckoutPreviewRequest;
import com.biharibazaar.api.order.dto.CheckoutPreviewResponse;
import com.biharibazaar.api.order.dto.CreateOrderRequest;
import com.biharibazaar.api.order.dto.OrderResponse;

public interface CheckoutService {

    /**
     * Prices the user's cart. Changes nothing and holds no stock.
     */
    CheckoutPreviewResponse preview(String userPublicId, CheckoutPreviewRequest request);

    /**
     * Places an order for the whole cart, holds its stock and empties the cart. Repeating a call with the
     * same key and request returns the same order, as it is now.
     */
    PlacedOrder placeOrder(String userPublicId, String idempotencyKey, CreateOrderRequest request);

    /**
     * @param replayed true when the order already existed
     */
    record PlacedOrder(OrderResponse order, boolean replayed) {
    }
}
