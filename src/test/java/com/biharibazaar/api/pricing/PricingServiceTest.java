package com.biharibazaar.api.pricing;

import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.pricing.domain.Coupon;
import com.biharibazaar.api.pricing.domain.CouponType;
import com.biharibazaar.api.pricing.service.PriceBreakdown;
import com.biharibazaar.api.pricing.service.PricingLine;
import com.biharibazaar.api.pricing.service.PricingRequest;
import com.biharibazaar.api.pricing.service.PricingServiceImpl;
import com.biharibazaar.api.shipping.domain.ServiceLevel;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

class PricingServiceTest {

    private final PricingFixture fixture = new PricingFixture();

    @Test
    void calculatesEveryPartOfTheBreakdown() {
        fixture.duties("10", 500);
        fixture.tax("NJ", "6.625", true, false, true);

        PriceBreakdown price = fixture.pricing("1.50", null)
                .price(PricingFixture.request(List.of(PricingFixture.line(1, 2, 1599, 1299)), null, 3550));

        assertThat(price.itemsSubtotal()).isEqualTo(PricingFixture.usd(3198));
        assertThat(price.itemDiscount()).isEqualTo(PricingFixture.usd(600));
        assertThat(price.packagingFee()).isEqualTo(PricingFixture.usd(150));
        assertThat(price.importDuties()).isEqualTo(PricingFixture.usd(260));
        assertThat(price.customsFees()).isEqualTo(PricingFixture.usd(500));
        // 6.625% of 25.98 + 35.50 + 1.50 = 4.172..., rounded to 4.17
        assertThat(price.salesTax()).isEqualTo(PricingFixture.usd(417));
        assertThat(price.total()).isEqualTo(PricingFixture.usd(2598 + 3550 + 150 + 260 + 500 + 417));
        assertThat(price.freeShippingApplied()).isFalse();
    }

    @Test
    void randomOrdersAlwaysAddUpToTheCent() {
        Random random = new Random(42);
        for (int run = 0; run < 5_000; run++) {
            PricingFixture f = new PricingFixture();
            f.duties(BigDecimal.valueOf(random.nextInt(1_000_000), 4).toPlainString(), random.nextInt(5_000));
            f.tax("NJ", BigDecimal.valueOf(random.nextInt(120_000), 4).toPlainString(), random.nextBoolean(),
                    random.nextBoolean(), random.nextBoolean());
            List<PricingLine> lines = new ArrayList<>();
            for (int i = 0; i < 1 + random.nextInt(12); i++) {
                long unit = 1 + random.nextInt(9_999);
                lines.add(PricingFixture.line(i, 1 + random.nextInt(20), unit + random.nextInt(2_000), unit));
            }
            boolean percentage = random.nextBoolean();
            f.coupon(new Coupon.CouponTerms(null, percentage ? CouponType.PERCENTAGE : CouponType.FLAT,
                    percentage ? BigDecimal.valueOf(1 + random.nextInt(10_000), 2) : null,
                    percentage ? null : PricingFixture.usd(1 + random.nextInt(20_000)), null,
                    random.nextBoolean() ? PricingFixture.usd(1 + random.nextInt(5_000)) : null, null, null, null, null,
                    false, true, random.nextBoolean() ? Set.of(10L) : Set.of(), Set.of()));

            PriceBreakdown p = f.pricing("0.99", random.nextBoolean() ? "50.00" : null)
                    .price(PricingFixture.request(lines, "save", random.nextInt(20_000)));

            assertThat(p.total()).isEqualTo(p.itemsSubtotal().minus(p.itemDiscount()).minus(p.couponDiscount())
                    .plus(p.shippingFee()).plus(p.packagingFee()).plus(p.importDuties()).plus(p.customsFees())
                    .plus(p.salesTax()));
            assertThat(total(p, PriceBreakdown.Line::couponDiscount)).isEqualTo(p.couponDiscount().amountMinor());
            assertThat(total(p, PriceBreakdown.Line::importDuty)).isEqualTo(p.importDuties().amountMinor());
            assertThat(total(p, PriceBreakdown.Line::net)).isEqualTo(
                    p.itemsSubtotal().minus(p.itemDiscount()).minus(p.couponDiscount()).amountMinor());
            for (int i = 0; i < lines.size(); i++) {
                assertThat(p.lines().get(i).net().isNegative()).isFalse();
                assertThat(p.lines().get(i).net().plus(p.lines().get(i).couponDiscount())).isEqualTo(lines.get(i).total());
            }
        }
    }

    @Test
    void freeShippingStartsExactlyAtTheThresholdAfterTheCouponAndOnlyForStandard() {
        PricingServiceImpl pricing = fixture.pricing("0.00", "50.00");
        Money fee = PricingFixture.usd(2000);

        assertThat(pricing.shippingFee(ServiceLevel.STANDARD, fee, PricingFixture.usd(5000)).isZero()).isTrue();
        assertThat(pricing.shippingFee(ServiceLevel.STANDARD, fee, PricingFixture.usd(4999))).isEqualTo(fee);
        assertThat(pricing.shippingFee(ServiceLevel.EXPRESS, fee, PricingFixture.usd(9000))).isEqualTo(fee);
        assertThat(fixture.pricing("0.00", null).shippingFee(ServiceLevel.STANDARD, fee, PricingFixture.usd(99999)))
                .isEqualTo(fee);

        fixture.duties("0", 0);
        fixture.coupon(new Coupon.CouponTerms(null, CouponType.FLAT, null, PricingFixture.usd(1), null, null, null, null,
                null, null, false, true, Set.of(), Set.of()));
        PriceBreakdown justBelow = pricing.price(
                PricingFixture.request(List.of(PricingFixture.line(1, 1, 5000, 5000)), "SAVE", 2000));
        assertThat(justBelow.freeShippingApplied()).isFalse();
        assertThat(justBelow.shippingFee()).isEqualTo(fee);
    }

    @Test
    void taxIsChargedOnlyWithAnEnabledRule() {
        fixture.duties("10", 500);
        PricingRequest request = PricingFixture.request(List.of(PricingFixture.line(1, 1, 1000, 1000)), null, 2000);

        assertThat(fixture.pricing("0.00", null).price(request).salesTax().isZero()).isTrue();
        fixture.tax("NJ", "10", true, true, false);
        assertThat(fixture.pricing("0.00", null).price(request).salesTax().isZero()).isTrue();
        fixture.tax("NJ", "10", true, true, true);
        // 10% of goods 10.00 + shipping 20.00 + duty 1.00 + customs fee 5.00
        assertThat(fixture.pricing("0.00", null).price(request).salesTax()).isEqualTo(PricingFixture.usd(360));
    }

    private static long total(PriceBreakdown price, Function<PriceBreakdown.Line, Money> part) {
        return price.lines().stream().mapToLong(line -> part.apply(line).amountMinor()).sum();
    }
}
