package com.biharibazaar.api.company.service;

import com.biharibazaar.api.company.domain.CompanySettings;
import com.biharibazaar.api.company.dto.CompanySettingsRequest;
import com.biharibazaar.api.company.dto.CompanySettingsResponse;

public interface CompanySettingsService {

    CompanySettingsResponse get();

    CompanySettingsResponse update(CompanySettingsRequest request);

    /**
     * For making documents.
     *
     * @param forExport also require the numbers customs documents need
     * @throws com.biharibazaar.api.common.error.BusinessRuleException COMPANY_SETTINGS_INCOMPLETE
     */
    CompanySettings require(boolean forExport);
}
