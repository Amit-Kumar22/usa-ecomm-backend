package com.biharibazaar.api.pricing;

import com.biharibazaar.api.common.error.ApiException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.pricing.domain.CustomsFeeSetting;
import com.biharibazaar.api.pricing.domain.DutyRate;
import com.biharibazaar.api.pricing.repository.CustomsFeeSettingRepository;
import com.biharibazaar.api.pricing.repository.DutyRateRepository;
import com.biharibazaar.api.pricing.service.ConfiguredDutyCalculator;
import com.biharibazaar.api.pricing.service.DutyCalculator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ConfiguredDutyCalculatorTest {

    private final DutyRateRepository rates = mock(DutyRateRepository.class);
    private final CustomsFeeSettingRepository fees = mock(CustomsFeeSettingRepository.class);
    private final ConfiguredDutyCalculator calculator = new ConfiguredDutyCalculator(rates, fees);

    @Test
    void theLongestMatchingHsCodeWinsAndEachLineIsRoundedHalfUp() {
        feeIsSet();
        when(rates.findByHsCodeIn(anyCollection())).thenReturn(List.of(rate("1905", "50"), rate("190590", "4.5")));

        DutyCalculator.Assessment result = calculator.assess(List.of(goods("19059010", 1000), goods("190510", 333),
                goods("190590", 100)));

        assertThat(result.perLine()).extracting(line -> line.duty().amountMinor()).containsExactly(45L, 167L, 5L);
        assertThat(result.customsFees()).isEqualTo(PricingFixture.usd(500));
    }

    @Test
    void missingSettingsStopCheckoutInsteadOfCountingAsZero() {
        assertNotConfigured("190590");
        feeIsSet();
        when(rates.findByHsCodeIn(anyCollection())).thenReturn(List.of());
        assertNotConfigured("190590");
        assertNotConfigured(null);
    }

    private void assertNotConfigured(String hsCode) {
        assertThatThrownBy(() -> calculator.assess(List.of(goods(hsCode, 1000))))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.DUTIES_NOT_CONFIGURED));
    }

    private void feeIsSet() {
        when(fees.findBySingleton(1)).thenReturn(Optional.of(new CustomsFeeSetting(PricingFixture.usd(500))));
    }

    private static DutyRate rate(String hsCode, String percent) {
        return new DutyRate(hsCode, new BigDecimal(percent), null);
    }

    private static DutyCalculator.Goods goods(String hsCode, long cents) {
        return new DutyCalculator.Goods(hsCode, PricingFixture.usd(cents));
    }
}
