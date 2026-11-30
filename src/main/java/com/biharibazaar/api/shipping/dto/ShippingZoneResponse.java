package com.biharibazaar.api.shipping.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.shipping.domain.ServiceLevel;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(name = "ShippingZone")
public record ShippingZoneResponse(
        String publicId,
        @Schema(example = "US-EAST") String code,
        @Schema(example = "East Coast") String name,
        @Schema(example = "[\"NJ\", \"NY\"]") List<String> states,
        boolean active,
        List<Rate> rates
) {

    @Schema(name = "ShippingZoneRate")
    public record Rate(ServiceLevel serviceLevel, @Schema(example = "1000") int upToWeightG, MoneyResponse price) {
    }
}
