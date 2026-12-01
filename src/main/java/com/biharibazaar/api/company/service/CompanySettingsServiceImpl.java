package com.biharibazaar.api.company.service;

import com.biharibazaar.api.common.error.ApiException;
import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.company.domain.CompanySettings;
import com.biharibazaar.api.company.dto.CompanySettingsRequest;
import com.biharibazaar.api.company.dto.CompanySettingsResponse;
import com.biharibazaar.api.company.repository.CompanySettingsRepository;
import com.biharibazaar.api.security.Role;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class CompanySettingsServiceImpl implements CompanySettingsService {

    private final CompanySettingsRepository repository;

    @Override
    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional(readOnly = true)
    public CompanySettingsResponse get() {
        return response(repository.findBySingleton(1).orElse(null));
    }

    @Override
    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional
    public CompanySettingsResponse update(CompanySettingsRequest request) {
        CompanySettings settings = repository.findBySingleton(1).orElseGet(CompanySettings::new);
        settings.update(request);
        log.info("Company settings updated");
        return response(repository.saveAndFlush(settings));
    }

    @Override
    @Transactional(readOnly = true, noRollbackFor = ApiException.class)
    public CompanySettings require(boolean forExport) {
        CompanySettings settings = repository.findBySingleton(1).orElseThrow(() -> new BusinessRuleException(
                ErrorCode.COMPANY_SETTINGS_INCOMPLETE, "An admin must fill in the company settings first."));
        if (forExport && !settings.missingForExport().isEmpty()) {
            throw new BusinessRuleException(ErrorCode.COMPANY_SETTINGS_INCOMPLETE,
                    "Company settings still need: " + String.join(", ", settings.missingForExport()) + ".");
        }
        return settings;
    }

    private static CompanySettingsResponse response(CompanySettings s) {
        if (s == null) {
            return new CompanySettingsResponse(false, List.of(), null, null, null, null, null, null, null, null, null, null,
                    null, null, null, null);
        }
        return new CompanySettingsResponse(true, s.missingForExport(), s.getLegalName(), s.getAddressLine1(),
                s.getAddressLine2(), s.getCity(), s.getState(), s.getPostalCode(), s.getCountryCode(), s.getPhone(),
                s.getEmail(), s.getIec(), s.getGstin(), s.getFssaiLicenseNo(), s.getFdaRegistrationNo(), s.getUpdatedAt());
    }
}
