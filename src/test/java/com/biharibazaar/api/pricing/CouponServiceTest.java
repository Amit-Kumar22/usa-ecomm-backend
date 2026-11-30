package com.biharibazaar.api.pricing;

import com.biharibazaar.api.common.error.ApiException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.pricing.domain.Coupon;
import com.biharibazaar.api.pricing.domain.CouponType;
import com.biharibazaar.api.pricing.service.CouponService;
import com.biharibazaar.api.pricing.service.PricingLine;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

class CouponServiceTest {

    private final PricingFixture fixture = new PricingFixture();
    private final List<PricingLine> lines =
            List.of(PricingFixture.line(1, 2, 1000, 1000), PricingFixture.line(2, 1, 3000, 3000));

    @Test
    void percentageIsCappedAndCodesIgnoreCaseAndSpaces() {
        fixture.coupon(terms(CouponType.PERCENTAGE, "10", null, null, 400L, Set.of(), Set.of()));

        CouponService.CouponDiscount discount = fixture.couponService.evaluate("  save ", PricingFixture.USER, lines, false);

        assertThat(cents(discount)).containsExactly(160L, 240L);
    }

    @Test
    void flatDiscountNeverExceedsTheEligibleGoods() {
        fixture.coupon(terms(CouponType.FLAT, null, 99_999L, null, null, Set.of(), Set.of(101L)));
        assertThat(cents(evaluate())).containsExactly(2000L, 0L);
    }

    @Test
    void categoryOrProductMatchIsEnough() {
        fixture.coupon(terms(CouponType.PERCENTAGE, "50", null, null, null, Set.of(12L), Set.of(101L)));
        assertThat(cents(evaluate())).containsExactly(1000L, 1500L);

        // Category 1 is the parent of both products' categories.
        fixture.coupon(terms(CouponType.PERCENTAGE, "50", null, null, null, Set.of(1L), Set.of()));
        assertThat(cents(evaluate())).containsExactly(1000L, 1500L);

        fixture.coupon(terms(CouponType.PERCENTAGE, "50", null, null, null, Set.of(777L), Set.of()));
        assertRejected("does not apply");
    }

    @Test
    void minimumOrderValueIsInclusive() {
        fixture.coupon(terms(CouponType.FLAT, null, 100L, 5000L, null, Set.of(), Set.of()));
        assertThat(cents(evaluate()).stream().mapToLong(Long::longValue).sum()).isEqualTo(100);

        fixture.coupon(terms(CouponType.FLAT, null, 100L, 5001L, null, Set.of(), Set.of()));
        assertRejected("at least 50.01 USD");
    }

    @Test
    void validityStartsInclusiveAndEndsExclusive() {
        Instant now = PricingFixture.NOW;
        fixture.coupon(window(now, now.plusSeconds(1), true));
        assertThat(evaluate()).isNotNull();
        fixture.coupon(window(now.plusSeconds(1), null, true));
        assertRejected("not valid");
        fixture.coupon(window(null, now, true));
        assertRejected("not valid");
        fixture.coupon(window(null, null, false));
        assertRejected("not valid");
        fixture.coupon(window(null, null, true)).softDelete(now);
        assertRejected("not valid");
    }

    @Test
    void usageLimitsAndFirstOrderRuleAreEnforced() {
        fixture.coupon(new Coupon.CouponTerms(null, CouponType.FLAT, null, PricingFixture.usd(100), null, null, null, null,
                5, 1, true, true, Set.of(), Set.of()));
        assertThat(evaluate()).isNotNull();

        fixture.hasOrders = true;
        assertRejected("first order");
        when(fixture.redemptions.countByCouponIdAndUserIdAndReleasedAtIsNull(99L, PricingFixture.USER)).thenReturn(1L);
        assertRejected("already used");
        when(fixture.redemptions.countByCouponIdAndReleasedAtIsNull(99L)).thenReturn(5L);
        assertRejected("fully used");
    }

    @Test
    void unknownCodeIsRejected() {
        assertRejected("not valid");
    }

    private CouponService.CouponDiscount evaluate() {
        return fixture.couponService.evaluate("SAVE", PricingFixture.USER, lines, false);
    }

    private void assertRejected(String reason) {
        assertThatThrownBy(this::evaluate).hasMessageContaining(reason).isInstanceOfSatisfying(ApiException.class,
                ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.COUPON_NOT_APPLICABLE));
    }

    private static List<Long> cents(CouponService.CouponDiscount discount) {
        return discount.perLine().stream().map(Money::amountMinor).toList();
    }

    private static Coupon.CouponTerms window(Instant from, Instant to, boolean active) {
        return new Coupon.CouponTerms(null, CouponType.FLAT, null, PricingFixture.usd(100), null, null, from, to, null, null,
                false, active, Set.of(), Set.of());
    }

    private static Coupon.CouponTerms terms(CouponType type, String percent, Long flat, Long minimum, Long cap,
                                            Set<Long> categories, Set<Long> products) {
        return new Coupon.CouponTerms(null, type, percent == null ? null : new BigDecimal(percent),
                flat == null ? null : PricingFixture.usd(flat), minimum == null ? null : PricingFixture.usd(minimum),
                cap == null ? null : PricingFixture.usd(cap), null, null, null, null, false, true, categories, products);
    }
}
