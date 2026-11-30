package com.biharibazaar.api.cart.service;

import com.biharibazaar.api.cart.dto.WishlistItemResponse;
import com.biharibazaar.api.common.web.PageResponse;

public interface WishlistService {

    PageResponse<WishlistItemResponse> list(String userPublicId, int page, int size);

    /**
     * Adds a product; does nothing when it is already there.
     */
    void add(String userPublicId, String productPublicId);

    /**
     * Removes a product; does nothing when it is not there.
     */
    void remove(String userPublicId, String productPublicId);
}
