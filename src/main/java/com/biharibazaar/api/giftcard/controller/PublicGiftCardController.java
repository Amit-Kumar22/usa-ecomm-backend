package com.biharibazaar.api.giftcard.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.giftcard.dto.GiftCardSettingsResponse;
import com.biharibazaar.api.giftcard.service.GiftCardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Storefront: gift cards", description = "What the gift card page needs to know")
@RestController
@RequestMapping(ApiPaths.PUBLIC + "/gift-cards")
@RequiredArgsConstructor
public class PublicGiftCardController {

    private final GiftCardService service;

    @Operation(summary = "Gift card options", description = "Hide the buy form when purchaseEnabled is false and the "
            + "redeem form when redeemEnabled is false")
    @ApiResponse(responseCode = "200", description = "Amounts and switches")
    @GetMapping("/options")
    public GiftCardSettingsResponse options() {
        return service.settings();
    }
}
