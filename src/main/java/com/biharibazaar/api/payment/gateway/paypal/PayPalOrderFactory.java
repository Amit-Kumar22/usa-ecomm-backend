package com.biharibazaar.api.payment.gateway.paypal;

import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.payment.gateway.GatewayOrder;
import com.biharibazaar.api.pricing.service.DiscountAllocator;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds the body for creating a PayPal order. PayPal requires {@code item_total} to equal the sum of
 * unit price x quantity, and {@code tax_total} to equal the sum of unit tax x quantity. Tax is therefore
 * spread across the lines, and a line whose tax does not divide evenly becomes two entries whose unit tax
 * differs by one cent.
 */
final class PayPalOrderFactory {

    private static final int MAX_NAME_LENGTH = 127;

    private PayPalOrderFactory() {
    }

    static PayPalMessages.CreateOrder create(GatewayOrder order, String brandName) {
        Money expected = order.itemTotal().minus(order.discount()).plus(order.shipping()).plus(order.handling()).plus(order.tax());
        if (!expected.equals(order.total())) {
            throw new IllegalArgumentException("The amounts of " + order.invoiceId() + " do not add up to its total");
        }
        GatewayOrder.Address address = order.address();
        PayPalMessages.PurchaseUnitRequest unit = new PayPalMessages.PurchaseUnitRequest(order.reference(), order.reference(),
                order.invoiceId(),
                new PayPalMessages.AmountWithBreakdown(order.total().currency(), order.total().toMajor().toPlainString(),
                        new PayPalMessages.Breakdown(PayPalMessages.Amount.of(order.itemTotal()),
                                PayPalMessages.Amount.of(order.shipping()), PayPalMessages.Amount.of(order.handling()),
                                PayPalMessages.Amount.of(order.tax()), PayPalMessages.Amount.of(order.discount()))),
                items(order),
                address == null ? null : new PayPalMessages.Shipping("SHIPPING", new PayPalMessages.Name(address.fullName()),
                        new PayPalMessages.Address(address.line1(), address.line2(), address.city(), address.state(),
                                address.postalCode(), address.countryCode())));
        // No address means digital goods, such as gift cards: PayPal asks for none.
        PayPalMessages.ExperienceContext context = new PayPalMessages.ExperienceContext(brandName,
                address == null ? "NO_SHIPPING" : "SET_PROVIDED_ADDRESS", "PAY_NOW", order.returnUrl(), order.cancelUrl());
        return new PayPalMessages.CreateOrder("CAPTURE", List.of(unit),
                new PayPalMessages.PaymentSource(new PayPalMessages.PayPalWallet(context, null, null)));
    }

    private static List<PayPalMessages.Item> items(GatewayOrder order) {
        long[] taxes = DiscountAllocator.split(order.tax().amountMinor(),
                order.items().stream().mapToLong(item -> item.netAmount().amountMinor()).toArray());
        List<PayPalMessages.Item> items = new ArrayList<>();
        String category = order.address() == null ? "DIGITAL_GOODS" : "PHYSICAL_GOODS";
        for (int i = 0; i < taxes.length; i++) {
            GatewayOrder.Item item = order.items().get(i);
            long unitTax = taxes[i] / item.quantity();
            int withExtraCent = (int) (taxes[i] % item.quantity());
            items.add(item(item, item.quantity() - withExtraCent, unitTax, category));
            if (withExtraCent > 0) {
                items.add(item(item, withExtraCent, unitTax + 1, category));
            }
        }
        return items;
    }

    private static PayPalMessages.Item item(GatewayOrder.Item item, int quantity, long unitTaxMinor, String category) {
        String name = item.name().length() <= MAX_NAME_LENGTH ? item.name() : item.name().substring(0, MAX_NAME_LENGTH);
        return new PayPalMessages.Item(name, item.sku(), Integer.toString(quantity),
                PayPalMessages.Amount.of(item.unitPrice()),
                PayPalMessages.Amount.of(Money.ofMinor(unitTaxMinor, item.unitPrice().currency())), category);
    }
}
