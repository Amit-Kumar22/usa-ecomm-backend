package com.biharibazaar.api.order.service;

import com.biharibazaar.api.catalog.service.StorefrontVariant;
import com.biharibazaar.api.pricing.service.PriceBreakdown;
import com.biharibazaar.api.shipping.service.Parcel;
import com.biharibazaar.api.shipping.service.ShippingQuote;
import com.biharibazaar.api.user.domain.Address;

import java.util.List;

/**
 * Everything checkout worked out for a cart.
 *
 * @param lines   cart lines, in the same order as {@code price.lines()}
 * @param options every available service level, including the selected one
 */
public record CheckoutQuote(Address address, List<Line> lines, Parcel parcel, ShippingQuote shipping,
                            List<ShippingQuote> options, PriceBreakdown price) {

    public record Line(StorefrontVariant variant, int quantity) {
    }
}
