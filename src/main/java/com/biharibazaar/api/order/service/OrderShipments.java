package com.biharibazaar.api.order.service;

import com.biharibazaar.api.order.dto.OrderShipmentResponse;

import java.util.List;

/**
 * What orders show about their parcels. Implemented by the shipping module.
 */
public interface OrderShipments {

    /**
     * Every parcel of the order, oldest first, also those still in the warehouse.
     */
    List<OrderShipmentResponse> forOrder(Long orderId);
}
