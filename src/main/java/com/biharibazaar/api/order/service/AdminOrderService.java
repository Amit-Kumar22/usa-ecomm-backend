package com.biharibazaar.api.order.service;

import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.order.dto.AdminOrderFilter;
import com.biharibazaar.api.order.dto.AdminOrderResponse;
import com.biharibazaar.api.order.dto.AdminOrderSummaryResponse;
import com.biharibazaar.api.order.dto.StatusOverrideRequest;
import org.springframework.data.domain.Pageable;

public interface AdminOrderService {

    PageResponse<AdminOrderSummaryResponse> search(AdminOrderFilter filter, Pageable pageable);

    AdminOrderResponse get(String orderPublicId);

    /**
     * Stops the warehouse from working on a paid order that has not been shipped.
     */
    AdminOrderResponse hold(String staffId, String orderPublicId, String reason);

    AdminOrderResponse resume(String staffId, String orderPublicId, String reason);

    AdminOrderResponse addNote(String staffId, String orderPublicId, String note);

    /**
     * Forces a status to correct a mistake. Moves no stock or money.
     */
    AdminOrderResponse override(String staffId, String orderPublicId, StatusOverrideRequest request);

    /**
     * UTF-8 CSV with a byte order mark, so that Excel reads it correctly.
     */
    byte[] exportCsv(AdminOrderFilter filter);
}
