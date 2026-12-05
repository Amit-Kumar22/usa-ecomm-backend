package com.biharibazaar.api.order.service;

import com.biharibazaar.api.cart.dto.CartIssue;
import com.biharibazaar.api.cart.service.CartLine;
import com.biharibazaar.api.cart.service.CartLineCheck;
import com.biharibazaar.api.catalog.service.StorefrontCatalog;
import com.biharibazaar.api.catalog.service.StorefrontVariant;
import com.biharibazaar.api.common.error.ApiException;
import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.FieldErrorItem;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.common.money.Currencies;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.inventory.service.StockAvailabilityService;
import com.biharibazaar.api.order.config.OrderProperties;
import com.biharibazaar.api.pricing.service.PriceBreakdown;
import com.biharibazaar.api.pricing.service.PricingLine;
import com.biharibazaar.api.pricing.service.PricingRequest;
import com.biharibazaar.api.pricing.service.PricingService;
import com.biharibazaar.api.settings.service.StoreSettingsProvider;
import com.biharibazaar.api.shipping.domain.ServiceLevel;
import com.biharibazaar.api.settings.service.StoreSettingsProvider;
import com.biharibazaar.api.shipping.service.Parcel;
import com.biharibazaar.api.settings.service.StoreSettingsProvider;
import com.biharibazaar.api.shipping.service.ParcelCalculator;
import com.biharibazaar.api.settings.service.StoreSettingsProvider;
import com.biharibazaar.api.shipping.service.ShippingQuote;
import com.biharibazaar.api.settings.service.StoreSettingsProvider;
import com.biharibazaar.api.shipping.service.ShippingQuoteRequest;
import com.biharibazaar.api.settings.service.StoreSettingsProvider;
import com.biharibazaar.api.shipping.service.ShippingRateProvider;
import com.biharibazaar.api.user.domain.Address;
import com.biharibazaar.api.user.domain.UsState;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.repository.AddressRepository;
import com.biharibazaar.api.user.service.UsStateDirectory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Validates and prices a cart from current data. Preview and order creation both use it, so they always
 * apply the same rules.
 */
@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY, noRollbackFor = ApiException.class)
public class CheckoutCalculator {

    private final StorefrontCatalog catalog;
    private final StockAvailabilityService stock;
    private final AddressRepository addressRepository;
    private final UsStateDirectory stateDirectory;
    private final ParcelCalculator parcelCalculator;
    private final ShippingRateProvider shippingRateProvider;
    private final PricingService pricingService;
    private final OrderProperties properties;
    private final StoreSettingsProvider storeSettings;

    /**
     * @param placingOrder locks the coupon, if any, until the transaction ends
     */
    public CheckoutQuote calculate(User user, List<CartLine> cart, String addressId, ServiceLevel serviceLevel,
                                   String couponCode, boolean placingOrder) {
        Address address = addressRepository.findByPublicIdAndUserAndDeletedAtIsNull(addressId, user)
                .orElseThrow(() -> NotFoundException.of("Address", addressId));
        if (stateDirectory.find(address.getStateCode()).filter(UsState::isShippable).isEmpty()) {
            throw shippingUnavailable("We do not ship to " + address.getStateCode() + ".");
        }
        List<CheckoutQuote.Line> lines = validLines(cart);

        Money goods = lines.stream().map(line -> line.variant().price().times(line.quantity()))
                .reduce(Money.zero(Currencies.SELLING), Money::plus);
        Money minimum = storeSettings.current().minOrderValue();
        if (goods.isLessThan(minimum)) {
            throw new BusinessRuleException(ErrorCode.MIN_ORDER_VALUE_NOT_MET, "The minimum order value is " + minimum + ".");
        }
        Parcel parcel = parcelCalculator.pack(lines.stream().map(line -> new ParcelCalculator.Item(line.quantity(),
                line.variant().shippingWeightG(), line.variant().lengthMm(), line.variant().widthMm(),
                line.variant().heightMm())).toList());
        if (parcel.packageWeightG() > properties.maxWeightG()) {
            throw new BusinessRuleException(ErrorCode.ORDER_TOO_HEAVY, "The packed order weighs " + parcel.packageWeightG()
                    + " g. The limit is " + properties.maxWeightG() + " g, so please remove some items.");
        }
        List<ShippingQuote> options = shippingRateProvider.quotes(
                new ShippingQuoteRequest(address.getStateCode(), address.getZip(), parcel, goods));
        ShippingQuote shipping = options.stream().filter(option -> option.serviceLevel() == serviceLevel).findFirst()
                .orElseThrow(() -> shippingUnavailable(serviceLevel + " shipping is not available for this address and weight."));

        PriceBreakdown price = pricingService.price(new PricingRequest(user.getId(),
                lines.stream().map(CheckoutCalculator::pricingLine).toList(), couponCode, placingOrder, serviceLevel,
                shipping.price(), address.getStateCode(), address.getZip()));
        return new CheckoutQuote(address, lines, parcel, shipping, options, price);
    }

    private List<CheckoutQuote.Line> validLines(List<CartLine> cart) {
        if (cart.isEmpty()) {
            throw new BusinessRuleException(ErrorCode.CART_EMPTY, "Your cart is empty.");
        }
        List<Long> ids = cart.stream().map(CartLine::variantId).toList();
        Map<Long, StorefrontVariant> variants = catalog.variantsByIds(ids);
        Map<Long, Long> sellable = stock.sellableQuantities(ids);
        List<FieldErrorItem> problems = new ArrayList<>();
        List<CheckoutQuote.Line> lines = new ArrayList<>();
        for (int i = 0; i < cart.size(); i++) {
            CartLine line = cart.get(i);
            StorefrontVariant variant = variants.get(line.variantId());
            // Price changes are covered by expectedTotal, so only availability and limits are checked here.
            for (CartIssue issue : CartLineCheck.issues(line.quantity(), null, variant,
                    sellable.getOrDefault(line.variantId(), 0L))) {
                problems.add(new FieldErrorItem("items[" + i + "]", variant.productName() + " (" + variant.variantName()
                        + "), variant " + variant.publicId() + ": " + issue, issue.name()));
            }
            lines.add(new CheckoutQuote.Line(variant, line.quantity()));
        }
        if (!problems.isEmpty()) {
            throw new ValidationException(ErrorCode.CART_NOT_READY, "Some items in your cart need attention.", problems);
        }
        return lines;
    }

    private static PricingLine pricingLine(CheckoutQuote.Line line) {
        StorefrontVariant variant = line.variant();
        return new PricingLine(variant.id(), variant.productId(), variant.categoryIds(), variant.hsCode(),
                line.quantity(), variant.regularPrice(), variant.price());
    }

    private static BusinessRuleException shippingUnavailable(String message) {
        return new BusinessRuleException(ErrorCode.SHIPPING_UNAVAILABLE, message);
    }
}
