package com.biharibazaar.api.pricing.service;

import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.pricing.domain.SalesTaxRule;
import com.biharibazaar.api.pricing.repository.SalesTaxRuleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.RoundingMode;

/**
 * Uses the state's admin-managed rule. Charges no tax in states without an enabled rule.
 */
@Service
@RequiredArgsConstructor
public class StateRuleSalesTaxCalculator implements SalesTaxCalculator {

    private final SalesTaxRuleRepository repository;

    @Override
    public Money calculate(TaxableOrder order) {
        return repository.findByStateCode(order.stateCode()).filter(SalesTaxRule::isEnabled).map(rule -> {
            Money base = order.goods();
            if (rule.isShippingTaxable()) {
                base = base.plus(order.shippingAndHandling());
            }
            if (rule.isDutiesTaxable()) {
                base = base.plus(order.dutiesAndFees());
            }
            return base.multiply(rule.getRatePercent().movePointLeft(2), RoundingMode.HALF_UP);
        }).orElseGet(() -> Money.zero(order.goods().currency()));
    }
}
