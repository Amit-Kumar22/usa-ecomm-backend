package com.biharibazaar.api.settings.service;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.common.money.Currencies;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.common.tx.AfterCommit;
import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.settings.domain.StoreSettings;
import com.biharibazaar.api.settings.dto.StoreInfoResponse;
import com.biharibazaar.api.settings.dto.StoreSettingsRequest;
import com.biharibazaar.api.settings.dto.StoreSettingsResponse;
import com.biharibazaar.api.settings.repository.StoreSettingsRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.Locale;

@Slf4j
@Service
@RequiredArgsConstructor
public class StoreSettingsServiceImpl implements StoreSettingsService {

    private final StoreSettingsRepository repository;
    private final StoreSettingsProvider provider;

    @Override
    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional(readOnly = true)
    public StoreSettingsResponse get() {
        return response(repository.findBySingleton(1).map(StoreSettingsProvider::of).orElseGet(provider::defaults));
    }

    @Override
    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional
    public StoreSettingsResponse update(StoreSettingsRequest request) {
        StoreSettings settings = repository.findBySingleton(1).orElseGet(StoreSettings::new);
        settings.update(Money.ofMajor(request.minOrderValue(), Currencies.SELLING),
                request.freeShippingThreshold() == null ? null
                        : Money.ofMajor(request.freeShippingThreshold(), Currencies.SELLING),
                Duration.ofMinutes(request.reservationTtlMinutes()),
                request.supportEmail().strip().toLowerCase(Locale.ROOT),
                request.supportWhatsapp() == null || request.supportWhatsapp().isBlank() ? null
                        : request.supportWhatsapp().strip());
        StoreSettings saved = repository.saveAndFlush(settings);
        AfterCommit.run(provider::invalidate);
        log.info("Store settings updated");
        return response(StoreSettingsProvider.of(saved));
    }

    @Override
    public StoreInfoResponse publicInfo() {
        StoreSettingsProvider.Effective current = provider.current();
        return new StoreInfoResponse(current.supportEmail(), current.supportWhatsapp(),
                MoneyResponse.of(current.minOrderValue()), MoneyResponse.of(current.freeShippingThreshold()));
    }

    private static StoreSettingsResponse response(StoreSettingsProvider.Effective settings) {
        return new StoreSettingsResponse(settings.saved(), MoneyResponse.of(settings.minOrderValue()),
                MoneyResponse.of(settings.freeShippingThreshold()), Math.toIntExact(settings.reservationTtl().toMinutes()),
                settings.supportEmail(), settings.supportWhatsapp(), settings.updatedAt());
    }
}
