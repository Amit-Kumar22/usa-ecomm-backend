package com.biharibazaar.api.order.service;

public interface OrderCancellationService {

    /**
     * Cancels the caller's order before it is packed. Does nothing when it is already cancelled.
     */
    void cancelByCustomer(String userPublicId, String orderPublicId, String reason);

    /**
     * Also cancels packed orders and orders on hold, but never one that has been shipped.
     */
    void cancelByStaff(String staffId, String orderPublicId, String reason);
}
