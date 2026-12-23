package com.biharibazaar.api.combo.service;

import com.biharibazaar.api.combo.domain.ComboItem;
import com.biharibazaar.api.combo.domain.ComboOffer;
import com.biharibazaar.api.common.money.Currencies;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.pricing.domain.CouponType;
import com.biharibazaar.api.pricing.service.ComboDiscountSource.ComboDiscounts;
import com.biharibazaar.api.pricing.service.PricingLine;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ComboPricerTest {

    @Test
    void eachUnitCountsOnceAndTheBiggerSavingWins() {
        List<PricingLine> lines = List.of(line(1L, "10.00", 2), line(2L, "6.00", 1), line(3L, "4.00", 1));
        ComboOffer small = combo("small", CouponType.FLAT, null, "1.00", new ComboItem(1L, 1), new ComboItem(3L, 1));
        ComboOffer big = combo("big", CouponType.PERCENTAGE, "25", null, new ComboItem(1L, 1), new ComboItem(2L, 1));

        ComboDiscounts result = ComboPricer.apply(lines, List.of(small, big));

        // big: 25% of 16.00 = 4.00 on one set; small then uses the second unit of item 1: 1.00.
        assertThat(result.applied()).extracting(c -> c.slug() + ":" + c.sets() + ":" + c.saving())
                .containsExactly("big:1:4.00 USD", "small:1:1.00 USD");
        assertThat(result.total()).isEqualTo(money("5.00"));
        assertThat(result.perLine().stream().mapToLong(Money::amountMinor).sum()).isEqualTo(500);
    }

    @Test
    void incompleteSetsGetNothingAndFlatIsCappedAtTheSetPrice() {
        List<PricingLine> lines = List.of(line(1L, "2.00", 1), line(2L, "1.00", 1));
        ComboOffer needsTwo = combo("two", CouponType.FLAT, null, "1.00", new ComboItem(1L, 2));
        ComboOffer huge = combo("huge", CouponType.FLAT, null, "50.00", new ComboItem(1L, 1), new ComboItem(2L, 1));

        ComboDiscounts result = ComboPricer.apply(lines, List.of(needsTwo, huge));

        assertThat(result.applied()).extracting(c -> c.slug()).containsExactly("huge");
        assertThat(result.total()).isEqualTo(money("3.00"));
        assertThat(result.perLine()).containsExactly(money("2.00"), money("1.00"));
    }

    private static PricingLine line(Long variantId, String price, int quantity) {
        return new PricingLine(variantId, variantId, Set.of(), "190590", quantity, money(price), money(price));
    }

    private static ComboOffer combo(String slug, CouponType type, String percent, String amount, ComboItem... items) {
        return new ComboOffer(new ComboOffer.ComboTerms(slug, slug, null, null, type,
                percent == null ? null : new BigDecimal(percent), amount == null ? null : money(amount),
                null, null, true, 0, List.of(items)));
    }

    private static Money money(String amount) {
        return Money.ofMajor(new BigDecimal(amount), Currencies.SELLING);
    }
}
