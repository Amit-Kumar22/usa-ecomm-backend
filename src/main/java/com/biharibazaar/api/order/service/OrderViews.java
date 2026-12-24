package com.biharibazaar.api.order.service;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.catalog.service.StorefrontVariant;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.domain.ShippingAddress;
import com.biharibazaar.api.order.dto.CheckoutPreviewResponse;
import com.biharibazaar.api.order.dto.DeliveryEstimateResponse;
import com.biharibazaar.api.order.dto.OrderItemResponse;
import com.biharibazaar.api.order.dto.OrderResponse;
import com.biharibazaar.api.order.dto.ParcelResponse;
import com.biharibazaar.api.order.dto.PricingResponse;
import com.biharibazaar.api.order.dto.ShippingAddressResponse;
import com.biharibazaar.api.pricing.service.PriceBreakdown;
import com.biharibazaar.api.pricing.service.PricingService;
import com.biharibazaar.api.shipping.service.ShippingQuote;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Builds checkout and order responses.
 */
@Component
@RequiredArgsConstructor
public class OrderViews {

    private final PricingService pricingService;
    private final Clock clock;

    public CheckoutPreviewResponse preview(CheckoutQuote quote, CheckoutRewards.Applied rewards) {
        PriceBreakdown price = quote.price();
        Money goods = price.itemsSubtotal().minus(price.itemDiscount()).minus(price.comboDiscount())
                .minus(price.couponDiscount());
        List<OrderItemResponse> items = IntStream.range(0, quote.lines().size()).mapToObj(i -> {
            StorefrontVariant v = quote.lines().get(i).variant();
            PriceBreakdown.Line line = price.lines().get(i);
            return new OrderItemResponse(v.publicId(), v.productPublicId(), v.sku(), v.productName(), v.variantName(),
                    v.hsCode(), quote.lines().get(i).quantity(), MoneyResponse.of(v.regularPrice()),
                    MoneyResponse.of(v.price()), MoneyResponse.of(line.comboDiscount()),
                    MoneyResponse.of(line.couponDiscount()), MoneyResponse.of(line.net()),
                    line.dutyRatePercent(), MoneyResponse.of(line.importDuty()));
        }).toList();
        List<CheckoutPreviewResponse.ShippingOption> options = quote.options().stream()
                .map(option -> new CheckoutPreviewResponse.ShippingOption(option.serviceLevel(),
                        MoneyResponse.of(pricingService.shippingFee(option.serviceLevel(), option.price(), goods)),
                        estimate(option)))
                .toList();
        return new CheckoutPreviewResponse(items, address(ShippingAddress.copyOf(quote.address())),
                quote.shipping().serviceLevel(), estimate(quote.shipping()), options,
                price.coupon() == null ? null : price.coupon().code(),
                price.combos().stream().map(combo -> new CheckoutPreviewResponse.AppliedCombo(combo.comboId(),
                        combo.slug(), combo.name(), combo.sets(), MoneyResponse.of(combo.saving()))).toList(),
                new PricingResponse(MoneyResponse.of(price.itemsSubtotal()), MoneyResponse.of(price.itemDiscount()),
                        MoneyResponse.of(price.comboDiscount()), MoneyResponse.of(price.couponDiscount()), MoneyResponse.of(price.shippingFee()),
                        price.freeShippingApplied(), MoneyResponse.of(price.packagingFee()),
                        MoneyResponse.of(price.importDuties()), MoneyResponse.of(price.customsFees()),
                        MoneyResponse.of(price.salesTax()), MoneyResponse.of(rewards.pointsDiscount()),
                        MoneyResponse.of(rewards.storeCredit()), MoneyResponse.of(rewards.amountDue())),
                rewards(rewards),
                new ParcelResponse(quote.parcel().itemsWeightG(), quote.parcel().boxWeightG(),
                        quote.parcel().volumetricWeightG(), quote.parcel().chargeableWeightG()),
                CustomerOrder.INCOTERM);
    }

    public OrderResponse order(CustomerOrder o) {
        List<OrderItemResponse> items = o.getItems().stream()
                .map(item -> new OrderItemResponse(item.getVariantPublicId(), item.getProductPublicId(), item.getSku(),
                        item.getProductName(), item.getVariantName(), item.getHsCode(), item.getQuantity(),
                        money(o, item.getRegularUnitPriceMinor()), money(o, item.getUnitPriceMinor()),
                        money(o, item.getComboDiscountMinor()),
                        money(o, item.getCouponDiscountMinor()), money(o, item.getNetAmountMinor()),
                        item.getDutyRatePercent(), money(o, item.getImportDutyMinor())))
                .toList();
        OrderResponse.Payment payment = o.isPayable(Instant.now(clock))
                ? new OrderResponse.Payment(o.getPublicId(), o.getOrderNumber(), MoneyResponse.of(o.total()),
                o.getPaymentExpiresAt())
                : null;
        return new OrderResponse(o.getPublicId(), o.getOrderNumber(), o.getStatus(), o.getPaymentStatus(), items,
                address(o.getShippingAddress()),
                o.getServiceLevel(),
                DeliveryEstimateResponse.of(o.getDeliveryMinBusinessDays(), o.getDeliveryMaxBusinessDays()),
                o.getCouponCode(),
                new PricingResponse(money(o, o.getItemsSubtotalMinor()), money(o, o.getItemDiscountMinor()),
                        money(o, o.getComboDiscountMinor()), money(o, o.getCouponDiscountMinor()), money(o, o.getShippingFeeMinor()), o.isFreeShippingApplied(),
                        money(o, o.getPackagingFeeMinor()), money(o, o.getImportDutiesMinor()),
                        money(o, o.getCustomsFeesMinor()), money(o, o.getSalesTaxMinor()),
                        money(o, o.getPointsDiscountMinor()), money(o, o.getStoreCreditMinor()),
                        money(o, o.getTotalMinor())),
                new ParcelResponse(o.getItemsWeightG(), o.getBoxWeightG(), o.getVolumetricWeightG(),
                        o.getChargeableWeightG()),
                o.getIncoterm(), o.getCreatedAt(), payment);
    }

    private static CheckoutPreviewResponse.Rewards rewards(CheckoutRewards.Applied applied) {
        CheckoutRewards.Summary s = applied.summary();
        return new CheckoutPreviewResponse.Rewards(s.pointsEnabled(), s.pointsBalance(), s.maxRedeemablePoints(),
                s.minRedeemPoints(), s.redeemPointsPerDollar(), applied.pointsRedeemed(), s.pointsToEarn(),
                s.storeCreditEnabled(), MoneyResponse.of(s.storeCreditBalance()));
    }

    private static MoneyResponse money(CustomerOrder order, long amountMinor) {
        return MoneyResponse.of(order.money(amountMinor));
    }

    private static DeliveryEstimateResponse estimate(ShippingQuote quote) {
        return DeliveryEstimateResponse.of(quote.estimate().minBusinessDays(), quote.estimate().maxBusinessDays());
    }

    public static ShippingAddressResponse address(ShippingAddress a) {
        return new ShippingAddressResponse(a.getFullName(), a.getPhone(), a.getLine1(), a.getLine2(), a.getCity(),
                a.getStateCode(), a.getZip(), a.getCountryCode(), a.getVerificationStatus());
    }
}
