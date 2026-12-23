package com.biharibazaar.api.pricing.service;

import com.biharibazaar.api.common.error.ApiException;
import com.biharibazaar.api.common.money.Currencies;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.pricing.config.PricingProperties;
import com.biharibazaar.api.settings.service.StoreSettingsProvider;
import com.biharibazaar.api.shipping.domain.ServiceLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.IntStream;

/**
 * Order of calculation: item discounts, combo offers, coupon (on what is left), free shipping, duties on the discounted goods, then
 * sales tax. Every percentage is rounded half up to the cent: duties per line, and tax once per order.
 */
@Service
@RequiredArgsConstructor
public class PricingServiceImpl implements PricingService {

    private final CouponService couponService;
    private final ComboDiscountSource comboDiscounts;
    private final DutyCalculator dutyCalculator;
    private final SalesTaxCalculator salesTaxCalculator;
    private final PricingProperties properties;
    private final StoreSettingsProvider storeSettings;

    @Override
    @Transactional(propagation = Propagation.MANDATORY, noRollbackFor = ApiException.class)
    public PriceBreakdown price(PricingRequest request) {
        List<PricingLine> lines = request.lines();
        Money zero = Money.zero(Currencies.SELLING);
        Money subtotal = sum(lines.stream().map(line -> line.regularUnitPrice().times(line.quantity())).toList());
        Money selling = sum(lines.stream().map(PricingLine::total).toList());

        ComboDiscountSource.ComboDiscounts combos = comboDiscounts.apply(lines);
        List<Money> comboShares = combos.perLine();
        Money comboDiscount = sum(comboShares);

        CouponService.CouponDiscount coupon = request.couponCode() == null || request.couponCode().isBlank() ? null
                : couponService.evaluate(request.couponCode(), request.userId(), lines, comboShares, request.lockCoupon());
        List<Money> couponShares = coupon == null ? lines.stream().map(line -> zero).toList() : coupon.perLine();
        Money couponDiscount = sum(couponShares);
        Money goods = selling.minus(comboDiscount).minus(couponDiscount);

        Money shipping = shippingFee(request.serviceLevel(), request.shippingFee(), goods);
        Money packaging = Money.ofMajor(properties.packagingFee(), Currencies.SELLING);

        List<DutyCalculator.Goods> dutiable = IntStream.range(0, lines.size())
                .mapToObj(i -> new DutyCalculator.Goods(lines.get(i).hsCode(),
                        lines.get(i).total().minus(comboShares.get(i)).minus(couponShares.get(i))))
                .toList();
        DutyCalculator.Assessment duties = dutyCalculator.assess(dutiable);
        Money importDuties = sum(duties.perLine().stream().map(DutyCalculator.LineDuty::duty).toList());
        Money tax = salesTaxCalculator.calculate(new SalesTaxCalculator.TaxableOrder(request.stateCode(), request.zip(),
                goods, shipping.plus(packaging), importDuties.plus(duties.customsFees())));

        List<PriceBreakdown.Line> pricedLines = IntStream.range(0, lines.size())
                .mapToObj(i -> new PriceBreakdown.Line(lines.get(i).variantId(), comboShares.get(i), couponShares.get(i),
                        dutiable.get(i).value(),
                        duties.perLine().get(i).ratePercent(), duties.perLine().get(i).duty()))
                .toList();
        Money total = goods.plus(shipping).plus(packaging).plus(importDuties).plus(duties.customsFees()).plus(tax);
        return new PriceBreakdown(subtotal, subtotal.minus(selling), comboDiscount, couponDiscount, shipping,
                shipping.isLessThan(request.shippingFee()), packaging, importDuties, duties.customsFees(), tax, total,
                coupon == null ? null : new PriceBreakdown.AppliedCoupon(coupon.couponId(), coupon.code()), combos.applied(),
                pricedLines);
    }

    @Override
    public Money shippingFee(ServiceLevel level, Money providerPrice, Money goods) {
        Money threshold = storeSettings.current().freeShippingThreshold();
        boolean free = threshold != null
                && properties.freeShippingServiceLevels().contains(level)
                && !goods.isLessThan(threshold);
        return free ? Money.zero(Currencies.SELLING) : providerPrice;
    }

    private static Money sum(List<Money> amounts) {
        return amounts.stream().reduce(Money.zero(Currencies.SELLING), Money::plus);
    }
}
