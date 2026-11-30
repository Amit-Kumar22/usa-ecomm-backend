package com.biharibazaar.api.pricing.service;

import com.biharibazaar.api.pricing.dto.CustomsFeeRequest;
import com.biharibazaar.api.pricing.dto.CustomsFeeResponse;
import com.biharibazaar.api.pricing.dto.DutyRateRequest;
import com.biharibazaar.api.pricing.dto.DutyRateResponse;
import com.biharibazaar.api.pricing.dto.SalesTaxRuleRequest;
import com.biharibazaar.api.pricing.dto.SalesTaxRuleResponse;

import java.util.List;

/**
 * Import duty, customs fee and sales tax settings.
 */
public interface AdminTaxService {

    List<DutyRateResponse> dutyRates();

    DutyRateResponse createDutyRate(DutyRateRequest request);

    DutyRateResponse updateDutyRate(String ratePublicId, DutyRateRequest request);

    void deleteDutyRate(String ratePublicId);

    CustomsFeeResponse customsFee();

    CustomsFeeResponse setCustomsFee(CustomsFeeRequest request);

    List<SalesTaxRuleResponse> salesTaxRules();

    /**
     * Creates or replaces the rule of a state.
     */
    SalesTaxRuleResponse setSalesTaxRule(String stateCode, SalesTaxRuleRequest request);
}
