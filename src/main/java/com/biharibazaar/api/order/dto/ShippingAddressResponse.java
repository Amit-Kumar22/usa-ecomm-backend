package com.biharibazaar.api.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "ShippingAddress")
public record ShippingAddressResponse(String fullName, String phone, String line1, String line2, String city,
                                      @Schema(example = "NJ") String state, String zip,
                                      @Schema(example = "US") String country) {
}
