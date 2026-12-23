package com.biharibazaar.api.order.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.shipping.domain.ServiceLevel;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(name = "CheckoutPreview")
public record CheckoutPreviewResponse(
        List<OrderItemResponse> items,
        ShippingAddressResponse shippingAddress,
        @Schema(example = "STANDARD") ServiceLevel serviceLevel,
        DeliveryEstimateResponse deliveryEstimate,
        @Schema(description = "Every service level available for this address and weight") List<ShippingOption> shippingOptions,
        @Schema(example = "WELCOME10") String couponCode,
        @Schema(description = "Combo offers found in the cart; their saving is pricing.comboDiscount") List<AppliedCombo> combos,
        PricingResponse pricing,
        ParcelResponse parcel,
        @Schema(example = "DDP") String incoterm
) {

    @Schema(name = "AppliedCombo")
    public record AppliedCombo(String comboId, @Schema(example = "chhath-puja-combo") String slug,
                               @Schema(example = "Chhath Puja Combo") String name,
                               @Schema(description = "Complete sets in the cart", example = "1") int sets,
                               MoneyResponse saving) {
    }

    @Schema(name = "ShippingOption")
    public record ShippingOption(ServiceLevel serviceLevel,
                                 @Schema(description = "After the free-shipping rule") MoneyResponse fee,
                                 DeliveryEstimateResponse deliveryEstimate) {
    }
}
