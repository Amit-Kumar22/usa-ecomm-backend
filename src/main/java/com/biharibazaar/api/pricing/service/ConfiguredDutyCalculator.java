package com.biharibazaar.api.pricing.service;

import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.pricing.domain.CustomsFeeSetting;
import com.biharibazaar.api.pricing.domain.DutyRate;
import com.biharibazaar.api.pricing.repository.CustomsFeeSettingRepository;
import com.biharibazaar.api.pricing.repository.DutyRateRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Uses the admin-managed HS code rates (the longest matching prefix wins) and the fixed customs fee.
 * There is no duty-free minimum. A missing rate or fee stops checkout instead of counting as zero,
 * because with DDP the business would have to pay the difference.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConfiguredDutyCalculator implements DutyCalculator {

    private static final int[] PREFIX_LENGTHS = {10, 8, 6, 4};
    private static final int PERCENT_SCALE = 2;

    private final DutyRateRepository rateRepository;
    private final CustomsFeeSettingRepository feeRepository;

    @Override
    public Assessment assess(List<Goods> goods) {
        Money customsFee = feeRepository.findBySingleton(1).map(CustomsFeeSetting::getFee).orElseThrow(() -> {
            log.error("Checkout is blocked: the customs fee is not set");
            return notConfigured();
        });
        Set<String> prefixes = goods.stream().flatMap(item -> prefixes(item.hsCode()).stream()).collect(Collectors.toSet());
        Map<String, BigDecimal> rates = rateRepository.findByHsCodeIn(prefixes).stream()
                .collect(Collectors.toMap(DutyRate::getHsCode, DutyRate::getRatePercent));
        List<LineDuty> lines = goods.stream().map(item -> {
            BigDecimal rate = prefixes(item.hsCode()).stream().map(rates::get).filter(Objects::nonNull).findFirst()
                    .orElseThrow(() -> {
                        log.error("Checkout is blocked: no duty rate for HS code {}", item.hsCode());
                        return notConfigured();
                    });
            return new LineDuty(rate, item.value().multiply(rate.movePointLeft(PERCENT_SCALE), RoundingMode.HALF_UP));
        }).toList();
        return new Assessment(lines, customsFee);
    }

    /**
     * Longest first; empty for goods without an HS code.
     */
    private static List<String> prefixes(String hsCode) {
        return hsCode == null ? List.of() : Arrays.stream(PREFIX_LENGTHS)
                .filter(length -> length <= hsCode.length()).mapToObj(length -> hsCode.substring(0, length)).toList();
    }

    private static BusinessRuleException notConfigured() {
        return new BusinessRuleException(ErrorCode.DUTIES_NOT_CONFIGURED,
                "We cannot calculate import duties for this order right now. Please contact support.");
    }
}
