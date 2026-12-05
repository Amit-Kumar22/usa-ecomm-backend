package com.biharibazaar.api.report.service;

import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.report.domain.ExchangeRate;
import com.biharibazaar.api.report.dto.ExchangeRateRequest;
import com.biharibazaar.api.report.dto.ExchangeRateResponse;
import com.biharibazaar.api.report.repository.ExchangeRateRepository;
import com.biharibazaar.api.security.Role;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExchangeRateServiceImpl implements ExchangeRateService {

    private final ExchangeRateRepository repository;

    @Override
    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional(readOnly = true)
    public PageResponse<ExchangeRateResponse> list(int page, int size) {
        return PageResponse.of(repository.findAllByOrderByEffectiveDateDesc(PageRequest.of(page, size)),
                ExchangeRateServiceImpl::view);
    }

    @Override
    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional
    public ExchangeRateResponse create(ExchangeRateRequest request) {
        requireFreeDate(request, null);
        ExchangeRate rate = repository.saveAndFlush(new ExchangeRate(request.rate(), request.effectiveDate(),
                note(request)));
        log.info("Exchange rate {} INR/USD from {} added", rate.getRate(), rate.getEffectiveDate());
        return view(rate);
    }

    @Override
    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional
    public ExchangeRateResponse update(String rateId, ExchangeRateRequest request) {
        ExchangeRate rate = require(rateId);
        requireFreeDate(request, rate);
        rate.update(request.rate(), request.effectiveDate(), note(request));
        return view(repository.saveAndFlush(rate));
    }

    @Override
    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional
    public void delete(String rateId) {
        ExchangeRate rate = require(rateId);
        repository.delete(rate);
        log.info("Exchange rate from {} deleted", rate.getEffectiveDate());
    }

    @Override
    @Transactional(readOnly = true)
    public ExchangeRates all() {
        return new ExchangeRates(repository.findAllByOrderByEffectiveDateAsc());
    }

    private void requireFreeDate(ExchangeRateRequest request, ExchangeRate current) {
        repository.findByEffectiveDate(request.effectiveDate())
                .filter(other -> current == null || !other.getId().equals(current.getId()))
                .ifPresent(other -> {
                    throw new ConflictException(ErrorCode.CONFLICT,
                            "A rate from " + request.effectiveDate() + " already exists. Change that one instead.");
                });
    }

    private ExchangeRate require(String rateId) {
        return repository.findByPublicId(rateId).orElseThrow(() -> NotFoundException.of("Exchange rate", rateId));
    }

    private static String note(ExchangeRateRequest request) {
        return request.note() == null || request.note().isBlank() ? null : request.note().strip();
    }

    private static ExchangeRateResponse view(ExchangeRate rate) {
        return new ExchangeRateResponse(rate.getPublicId(), rate.getBaseCurrency(), rate.getQuoteCurrency(),
                rate.getRate().stripTrailingZeros(), rate.getEffectiveDate(), rate.getNote(), rate.getUpdatedBy(),
                rate.getUpdatedAt());
    }
}
