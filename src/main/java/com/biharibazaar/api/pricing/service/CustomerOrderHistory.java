package com.biharibazaar.api.pricing.service;

/**
 * What pricing needs to know about past orders. Implemented by the order module.
 */
public interface CustomerOrderHistory {

    /**
     * @return true if the user has any order that did not expire unpaid
     */
    boolean hasOrders(Long userId);
}
