package com.biharibazaar.api.giftcard.controller;

import com.biharibazaar.api.giftcard.dto.*;
import com.biharibazaar.api.giftcard.service.GiftCardPurchaseService;
import com.biharibazaar.api.giftcard.service.GiftCardService;
import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.security.CurrentUser;
import com.biharibazaar.api.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Gift cards", description = "Redeem a gift card into store credit, check one, or buy one with PayPal")
@RestController
@Validated
@RequestMapping(ApiPaths.V1 + "/me/gift-cards")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not signed in")
})
public class GiftCardController {

    private final GiftCardService service;
    private final GiftCardPurchaseService purchaseService;

    @Operation(summary = "Check a gift card", description = "Amount, status (ACTIVE, REDEEMED, DISABLED, EXPIRED) and "
            + "expiry. Limited to 10 tries in 10 minutes")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The card"),
            @ApiResponse(responseCode = "400", description = "Unknown code"),
            @ApiResponse(responseCode = "429", description = "Too many tries")
    })
    @PostMapping("/check")
    public GiftCardCheckResponse check(@Valid @RequestBody GiftCardCodeRequest request) {
        return service.check(CurrentUser.publicId(), request.code());
    }

    @Operation(summary = "Redeem a gift card", description = "Adds its full value to my store credit, used at checkout "
            + "with useStoreCredit. Needs store credit switched on in the rewards settings")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Added to store credit"),
            @ApiResponse(responseCode = "400", description = "Unknown code"),
            @ApiResponse(responseCode = "409", description = "Already used"),
            @ApiResponse(responseCode = "422", description = "Expired, disabled, or store credit is off"),
            @ApiResponse(responseCode = "429", description = "Too many tries")
    })
    @PostMapping("/redeem")
    public GiftCardRedeemResponse redeem(@Valid @RequestBody GiftCardCodeRequest request) {
        return service.redeem(CurrentUser.publicId(), request.code());
    }

    @Operation(summary = "Buy a gift card", description = "Creates a PayPal payment; open approveUrl. PayPal returns to "
            + "the usual payment return page with ?giftCard={purchaseId}&token={paypalOrderId}; then call capture. The "
            + "code is emailed to recipientEmail once paid")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Created; open approveUrl"),
            @ApiResponse(responseCode = "400", description = "Amount out of range"),
            @ApiResponse(responseCode = "422", description = "Buying gift cards is off, or PayPal is not set up")
    })
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping("/purchases")
    public GiftCardPurchaseResponse buy(@Valid @RequestBody GiftCardPurchaseRequest request) {
        return purchaseService.start(CurrentUser.publicId(), request);
    }

    @Operation(summary = "Finish buying a gift card", description = "After PayPal approval. Safe to call again; the "
            + "webhook also finishes it if the page is closed")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "status PAID: the card was emailed"),
            @ApiResponse(responseCode = "404", description = "Not my purchase, or the PayPal id does not match")
    })
    @PostMapping("/purchases/{purchaseId}/capture")
    public GiftCardPurchaseResponse capture(@PathVariable String purchaseId,
                                            @Valid @RequestBody GiftCardCaptureRequest request) {
        return purchaseService.capture(CurrentUser.publicId(), purchaseId, request.paypalOrderId());
    }

    @Operation(summary = "Gift cards I bought", description = "Newest first")
    @ApiResponse(responseCode = "200", description = "A page of purchases")
    @GetMapping("/purchases")
    public PageResponse<GiftCardPurchaseResponse> purchases(@RequestParam(defaultValue = "0") @Min(0) int page,
                                                            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return purchaseService.mine(CurrentUser.publicId(), page, size);
    }
}
