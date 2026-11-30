package com.biharibazaar.api.pricing.service;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.common.money.Currencies;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.pricing.domain.CustomsFeeSetting;
import com.biharibazaar.api.pricing.domain.DutyRate;
import com.biharibazaar.api.pricing.domain.SalesTaxRule;
import com.biharibazaar.api.pricing.dto.CustomsFeeRequest;
import com.biharibazaar.api.pricing.dto.CustomsFeeResponse;
import com.biharibazaar.api.pricing.dto.DutyRateRequest;
import com.biharibazaar.api.pricing.dto.DutyRateResponse;
import com.biharibazaar.api.pricing.dto.SalesTaxRuleRequest;
import com.biharibazaar.api.pricing.dto.SalesTaxRuleResponse;
import com.biharibazaar.api.pricing.repository.CustomsFeeSettingRepository;
import com.biharibazaar.api.pricing.repository.DutyRateRepository;
import com.biharibazaar.api.pricing.repository.SalesTaxRuleRepository;
import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.user.service.UsStateDirectory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Slf4j
@Service
@RequiredArgsConstructor
@PreAuthorize(Role.HAS_ADMIN)
public class AdminTaxServiceImpl implements AdminTaxService {

    private final DutyRateRepository dutyRateRepository;
    private final CustomsFeeSettingRepository feeRepository;
    private final SalesTaxRuleRepository taxRuleRepository;
    private final UsStateDirectory stateDirectory;

    @Override
    @Transactional(readOnly = true)
    public List<DutyRateResponse> dutyRates() {
        return dutyRateRepository.findAllByOrderByHsCodeAsc().stream().map(AdminTaxServiceImpl::response).toList();
    }

    @Override
    @Transactional
    public DutyRateResponse createDutyRate(DutyRateRequest request) {
        String hsCode = digits(request.hsCode());
        requireUnused(hsCode, null);
        DutyRate rate = dutyRateRepository.saveAndFlush(new DutyRate(hsCode, request.ratePercent(), request.description()));
        log.info("Set the duty rate of HS {} to {}%", hsCode, request.ratePercent().toPlainString());
        return response(rate);
    }

    @Override
    @Transactional
    public DutyRateResponse updateDutyRate(String ratePublicId, DutyRateRequest request) {
        DutyRate rate = requireRate(ratePublicId);
        String hsCode = digits(request.hsCode());
        requireUnused(hsCode, rate);
        rate.update(hsCode, request.ratePercent(), request.description());
        log.info("Set the duty rate of HS {} to {}%", hsCode, request.ratePercent().toPlainString());
        return response(dutyRateRepository.saveAndFlush(rate));
    }

    @Override
    @Transactional
    public void deleteDutyRate(String ratePublicId) {
        DutyRate rate = requireRate(ratePublicId);
        dutyRateRepository.delete(rate);
        log.info("Deleted the duty rate of HS {}", rate.getHsCode());
    }

    @Override
    @Transactional(readOnly = true)
    public CustomsFeeResponse customsFee() {
        return feeRepository.findBySingleton(1)
                .map(setting -> new CustomsFeeResponse(true, MoneyResponse.of(setting.getFee())))
                .orElseGet(() -> new CustomsFeeResponse(false, null));
    }

    @Override
    @Transactional
    public CustomsFeeResponse setCustomsFee(CustomsFeeRequest request) {
        Money fee = Money.ofMajor(request.fee(), Currencies.SELLING);
        feeRepository.findBySingleton(1).ifPresentOrElse(setting -> setting.change(fee),
                () -> feeRepository.save(new CustomsFeeSetting(fee)));
        log.info("Set the customs fee to {}", fee);
        return new CustomsFeeResponse(true, MoneyResponse.of(fee));
    }

    @Override
    @Transactional(readOnly = true)
    public List<SalesTaxRuleResponse> salesTaxRules() {
        return taxRuleRepository.findAllByOrderByStateCodeAsc().stream().map(AdminTaxServiceImpl::response).toList();
    }

    @Override
    @Transactional
    public SalesTaxRuleResponse setSalesTaxRule(String stateCode, SalesTaxRuleRequest request) {
        String code = stateCode.toUpperCase(Locale.ROOT);
        if (stateDirectory.find(code).isEmpty()) {
            throw ValidationException.ofField("stateCode", "Unknown state " + code, "Exists");
        }
        SalesTaxRule rule = taxRuleRepository.findByStateCode(code).orElseGet(() -> new SalesTaxRule(code));
        rule.update(request.ratePercent(), request.shippingTaxable(), request.dutiesTaxable(), request.enabled());
        log.info("Set the sales tax of {} to {}% (enabled: {})", code, request.ratePercent().toPlainString(), request.enabled());
        return response(taxRuleRepository.saveAndFlush(rule));
    }

    private void requireUnused(String hsCode, DutyRate except) {
        dutyRateRepository.findByHsCode(hsCode).filter(found -> !found.equals(except)).ifPresent(found -> {
            throw new ConflictException(ErrorCode.DUTY_RATE_ALREADY_EXISTS, "HS code " + hsCode + " already has a rate.");
        });
    }

    private DutyRate requireRate(String publicId) {
        return dutyRateRepository.findByPublicId(publicId).orElseThrow(() -> NotFoundException.of("Duty rate", publicId));
    }

    private static String digits(String hsCode) {
        return hsCode.replace(".", "");
    }

    private static DutyRateResponse response(DutyRate rate) {
        return new DutyRateResponse(rate.getPublicId(), rate.getHsCode(), rate.getRatePercent(), rate.getDescription(),
                rate.getUpdatedAt());
    }

    private static SalesTaxRuleResponse response(SalesTaxRule rule) {
        return new SalesTaxRuleResponse(rule.getStateCode(), rule.getRatePercent(), rule.isShippingTaxable(),
                rule.isDutiesTaxable(), rule.isEnabled(), rule.getUpdatedAt());
    }
}
