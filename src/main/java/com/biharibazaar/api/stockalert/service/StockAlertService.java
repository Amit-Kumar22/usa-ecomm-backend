package com.biharibazaar.api.stockalert.service;

import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.stockalert.dto.StockAlertRequest;
import com.biharibazaar.api.stockalert.dto.StockAlertResponse;

public interface StockAlertService {

    /**
     * Subscribes the caller to an out-of-stock variant. Subscribing again to the same variant returns the
     * existing alert.
     */
    StockAlertResponse subscribe(String userPublicId, StockAlertRequest request);

    /**
     * Active and already sent alerts, newest first.
     */
    PageResponse<StockAlertResponse> list(String userPublicId, int page, int size);

    void cancel(String userPublicId, String alertPublicId);
}
