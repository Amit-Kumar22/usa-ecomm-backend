package com.biharibazaar.api.segment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

@Schema(name = "SegmentCouponsRequest")
public record SegmentCouponsRequest(
        @Schema(description = "Coupon codes that only this segment's customers can use. A coupon linked to several "
                + "segments works for members of any of them. Empty list: no coupons", example = "[\"LOYAL10\"]")
        @NotNull @Size(max = 50) List<@NotBlank @Size(max = 40) String> couponCodes
) {
}
