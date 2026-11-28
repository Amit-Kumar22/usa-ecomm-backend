package com.biharibazaar.api.procurement.service;

import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.procurement.dto.CancelRequest;
import com.biharibazaar.api.procurement.dto.PurchaseOrderFilter;
import com.biharibazaar.api.procurement.dto.PurchaseOrderRequest;
import com.biharibazaar.api.procurement.dto.PurchaseOrderResponse;
import org.springframework.data.domain.Pageable;

/**
 * Purchase order lifecycle: DRAFT → SENT → PARTIALLY_RECEIVED → RECEIVED, or CANCELLED before any receipt.
 */
public interface PurchaseOrderService {

    PageResponse<PurchaseOrderResponse> search(PurchaseOrderFilter filter, Pageable pageable);

    PurchaseOrderResponse get(String purchaseOrderId);

    PurchaseOrderResponse create(PurchaseOrderRequest request);

    PurchaseOrderResponse update(String purchaseOrderId, PurchaseOrderRequest request);

    PurchaseOrderResponse send(String purchaseOrderId);

    PurchaseOrderResponse cancel(String purchaseOrderId, CancelRequest request);
}
