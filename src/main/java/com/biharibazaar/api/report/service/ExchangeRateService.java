package com.biharibazaar.api.report.service;

import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.report.dto.ExchangeRateRequest;
import com.biharibazaar.api.report.dto.ExchangeRateResponse;

public interface ExchangeRateService {

    PageResponse<ExchangeRateResponse> list(int page, int size);

    ExchangeRateResponse create(ExchangeRateRequest request);

    ExchangeRateResponse update(String rateId, ExchangeRateRequest request);

    void delete(String rateId);

    ExchangeRates all();
}
