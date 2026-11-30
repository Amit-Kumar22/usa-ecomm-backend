package com.biharibazaar.api.payment.gateway;

import com.biharibazaar.api.common.money.Money;

import java.util.List;

/**
 * An order to be paid. {@code itemTotal - discount + shipping + handling + tax} equals {@code total}.
 *
 * @param reference   our order publicId
 * @param invoiceId   our order number
 * @param tax         sales tax, import duties and customs fees
 */
public record GatewayOrder(String reference, String invoiceId, List<Item> items, Money itemTotal, Money discount,
                           Money shipping, Money handling, Money tax, Money total, Address address, String returnUrl,
                           String cancelUrl) {

    /**
     * @param netAmount line value after discounts, used to spread the tax across the items
     */
    public record Item(String name, String sku, int quantity, Money unitPrice, Money netAmount) {
    }

    public record Address(String fullName, String line1, String line2, String city, String state, String postalCode,
                          String countryCode) {
    }
}
