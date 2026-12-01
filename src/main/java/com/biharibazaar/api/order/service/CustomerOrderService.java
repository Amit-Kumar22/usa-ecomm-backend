package com.biharibazaar.api.order.service;

import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.order.dto.OrderDetailResponse;
import com.biharibazaar.api.order.dto.OrderSummaryResponse;

public interface CustomerOrderService {

    PageResponse<OrderSummaryResponse> list(String userPublicId, int page, int size);

    OrderDetailResponse get(String userPublicId, String orderPublicId);

    /**
     * Checks that the order belongs to the caller.
     *
     * @return the order's id
     */
    Long requireOwn(String userPublicId, String orderPublicId);
}
