package com.biharibazaar.api.pricing;

import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.pricing.config.PricingProperties;
import com.biharibazaar.api.settings.service.StoreSettingsProvider;
import com.biharibazaar.api.pricing.domain.Coupon;
import com.biharibazaar.api.pricing.domain.CustomsFeeSetting;
import com.biharibazaar.api.pricing.domain.DutyRate;
import com.biharibazaar.api.pricing.domain.SalesTaxRule;
import com.biharibazaar.api.pricing.repository.CouponRedemptionRepository;
import com.biharibazaar.api.pricing.repository.CouponRepository;
import com.biharibazaar.api.pricing.repository.CustomsFeeSettingRepository;
import com.biharibazaar.api.pricing.repository.DutyRateRepository;
import com.biharibazaar.api.pricing.repository.SalesTaxRuleRepository;
import com.biharibazaar.api.pricing.service.ComboDiscountSource;
import com.biharibazaar.api.pricing.service.ConfiguredDutyCalculator;
import com.biharibazaar.api.pricing.service.CouponServiceImpl;
import com.biharibazaar.api.pricing.service.PricingLine;
import com.biharibazaar.api.pricing.service.PricingRequest;
import com.biharibazaar.api.pricing.service.PricingServiceImpl;
import com.biharibazaar.api.pricing.service.StateRuleSalesTaxCalculator;
import com.biharibazaar.api.shipping.domain.ServiceLevel;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The real pricing services on top of mocked repositories.
 */
class PricingFixture {

    static final Instant NOW = Instant.parse("2026-11-30T10:00:00Z");
    static final Long USER = 7L;
    static final String HS = "190590";

    final CouponRepository coupons = mock(CouponRepository.class);
    final CouponRedemptionRepository redemptions = mock(CouponRedemptionRepository.class);
    final DutyRateRepository dutyRates = mock(DutyRateRepository.class);
    final CustomsFeeSettingRepository customsFees = mock(CustomsFeeSettingRepository.class);
    final SalesTaxRuleRepository taxRules = mock(SalesTaxRuleRepository.class);
    boolean hasOrders;

    final CouponServiceImpl couponService = new CouponServiceImpl(coupons, redemptions, userId -> hasOrders,
            Clock.fixed(NOW, ZoneOffset.UTC), com.biharibazaar.api.pricing.service.CouponAudience.anyone());

    ComboDiscountSource combos = ComboDiscountSource.none();

    PricingServiceImpl pricing(String packagingFee, String freeShippingThreshold) {
        return new PricingServiceImpl(couponService, combos, new ConfiguredDutyCalculator(dutyRates, customsFees),
                new StateRuleSalesTaxCalculator(taxRules), new PricingProperties(new BigDecimal(packagingFee),
                freeShippingThreshold == null ? null : new BigDecimal(freeShippingThreshold), Set.of(ServiceLevel.STANDARD)),
                storeSettings(freeShippingThreshold));
    }

    private static StoreSettingsProvider storeSettings(String freeShippingThreshold) {
        StoreSettingsProvider provider = mock(StoreSettingsProvider.class);
        when(provider.current()).thenReturn(new StoreSettingsProvider.Effective(false, Money.zero("USD"),
                freeShippingThreshold == null ? null : Money.ofMajor(new BigDecimal(freeShippingThreshold), "USD"),
                Duration.ofMinutes(15), "support@example.com", null, null));
        return provider;
    }

    void duties(String percent, long customsFeeCents) {
        when(dutyRates.findByHsCodeIn(anyCollection())).thenReturn(List.of(new DutyRate(HS, new BigDecimal(percent), null)));
        when(customsFees.findBySingleton(1)).thenReturn(Optional.of(new CustomsFeeSetting(usd(customsFeeCents))));
    }

    void tax(String state, String percent, boolean shipping, boolean duties, boolean enabled) {
        SalesTaxRule rule = new SalesTaxRule(state);
        rule.update(new BigDecimal(percent), shipping, duties, enabled);
        when(taxRules.findByStateCode(state)).thenReturn(Optional.of(rule));
    }

    Coupon coupon(Coupon.CouponTerms terms) {
        Coupon coupon = new Coupon("SAVE", terms);
        ReflectionTestUtils.setField(coupon, "id", 99L);
        when(coupons.findByCode("SAVE")).thenReturn(Optional.of(coupon));
        return coupon;
    }

    static PricingLine line(long id, int quantity, long regular, long price) {
        return new PricingLine(id, 100 + id, Set.of(10 + id, 1L), HS, quantity, usd(regular), usd(price));
    }

    static PricingRequest request(List<PricingLine> lines, String coupon, long shippingCents) {
        return new PricingRequest(USER, lines, coupon, false, ServiceLevel.STANDARD, usd(shippingCents), "NJ", "07001");
    }

    static Money usd(long cents) {
        return Money.ofMinor(cents, "USD");
    }
}
