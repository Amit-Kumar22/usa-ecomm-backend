package com.biharibazaar.api.shipping.service;

import com.biharibazaar.api.common.money.Money;

/**
 * @param declaredValue value of the goods, which live carriers may need for insurance
 */
public record ShippingQuoteRequest(String stateCode, String zip, Parcel parcel, Money declaredValue) {
}
