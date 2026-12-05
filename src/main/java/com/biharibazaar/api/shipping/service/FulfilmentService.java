package com.biharibazaar.api.shipping.service;

import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.order.domain.OrderStatus;
import com.biharibazaar.api.shipping.dto.BookShipmentRequest;
import com.biharibazaar.api.shipping.dto.PackRequest;
import com.biharibazaar.api.shipping.dto.PriorNoticeRequest;
import com.biharibazaar.api.shipping.dto.ScanRequest;
import com.biharibazaar.api.shipping.dto.ShippingCostRequest;
import com.biharibazaar.api.shipping.dto.TrackingUpdateRequest;
import com.biharibazaar.api.shipping.dto.WarehouseOrderResponse;
import com.biharibazaar.api.shipping.dto.WarehouseOrderSummary;

/**
 * Warehouse work on an order's open parcel: the original one, or a replacement.
 */
public interface FulfilmentService {

    /**
     * @param status PAID, PROCESSING or PACKED; null for all work, including replacement parcels
     */
    PageResponse<WarehouseOrderSummary> queue(OrderStatus status, int page, int size);

    WarehouseOrderResponse get(String orderPublicId);

    /**
     * Creates the pick list. Does nothing when picking has already started.
     */
    WarehouseOrderResponse startPicking(String staffId, String orderPublicId);

    WarehouseOrderResponse scan(String staffId, String orderPublicId, ScanRequest request);

    WarehouseOrderResponse pack(String staffId, String orderPublicId, PackRequest request);

    WarehouseOrderResponse recordPriorNotice(String staffId, String orderPublicId, PriorNoticeRequest request);

    WarehouseOrderResponse book(String staffId, String orderPublicId, BookShipmentRequest request);

    WarehouseOrderResponse cancelBooking(String staffId, String orderPublicId);

    /**
     * The courier has the parcel: deducts the stock and marks the order as shipped.
     */
    WarehouseOrderResponse handOver(String staffId, String orderPublicId);

    /**
     * Adds a tracking update. An update older than the latest one only goes into the timeline. Repeating an
     * update does nothing.
     */
    WarehouseOrderResponse track(String staffId, String shipmentPublicId, TrackingUpdateRequest request);

    /**
     * Records what the courier billed us, for the shipping cost report.
     */
    WarehouseOrderResponse recordShippingCost(String shipmentPublicId, ShippingCostRequest request);
}
