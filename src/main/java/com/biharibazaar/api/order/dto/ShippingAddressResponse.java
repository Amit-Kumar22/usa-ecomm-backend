package com.biharibazaar.api.order.dto;

import com.biharibazaar.api.user.domain.AddressCheckStatus;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "ShippingAddress")
public record ShippingAddressResponse(String fullName, String phone, String line1, String line2, String city,
                                      @Schema(example = "NJ") String state, String zip,
                                      @Schema(example = "US") String country,
                                      @Schema(description = "USPS check when the order was placed; empty for older orders")
                                      AddressCheckStatus verificationStatus) {
}
