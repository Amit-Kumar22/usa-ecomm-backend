package com.biharibazaar.api.pricing.service;

import com.biharibazaar.api.common.money.Currencies;
import com.biharibazaar.api.common.money.Money;

import java.util.List;

/**
 * Finds the combo offers a set of lines qualifies for. Implemented by the combo module.
 */
@FunctionalInterface
public interface ComboDiscountSource {

    /**
     * @param lines priced at selling prices, before coupons
     */
    ComboDiscounts apply(List<PricingLine> lines);

    static ComboDiscountSource none() {
        return ComboDiscounts::none;
    }

    /**
     * @param perLine discount of each line, in the order of the lines given; never more than the line total
     */
    record ComboDiscounts(List<Money> perLine, List<AppliedCombo> applied) {

        public static ComboDiscounts none(List<PricingLine> lines) {
            return new ComboDiscounts(lines.stream().map(line -> Money.zero(Currencies.SELLING)).toList(), List.of());
        }

        public Money total() {
            return perLine.stream().reduce(Money.zero(Currencies.SELLING), Money::plus);
        }
    }

    /**
     * @param sets   complete sets found in the cart
     * @param saving total saving of those sets
     */
    record AppliedCombo(String comboId, String slug, String name, int sets, Money saving) {
    }
}
