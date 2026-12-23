package com.biharibazaar.api.giftcard.controller;

import com.biharibazaar.api.giftcard.domain.GiftCardStatus;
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

@Tag(name = "Admin: gift cards", description = "Issue, find and disable gift cards; gift card settings; refund a "
        + "bought card. Changes: ADMIN and SUPER_ADMIN; viewing: also SUPPORT.")
@RestController
@Validated
@RequestMapping(ApiPaths.ADMIN + "/gift-cards")
@PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not signed in"),
        @ApiResponse(responseCode = "403", description = "Wrong role")
})
public class AdminGiftCardController {

    private final GiftCardService service;
    private final GiftCardPurchaseService purchaseService;

    @Operation(summary = "Gift card settings")
    @ApiResponse(responseCode = "200", description = "The settings")
    @GetMapping("/settings")
    public GiftCardSettingsResponse settings() {
        return service.settings();
    }

    @Operation(summary = "Change gift card settings", description = "Send every field. Redeeming needs store credit "
            + "switched on in the rewards settings")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Saved"),
            @ApiResponse(responseCode = "400", description = "Invalid value")
    })
    @PutMapping("/settings")
    public GiftCardSettingsResponse updateSettings(@Valid @RequestBody GiftCardSettingsRequest request) {
        return service.updateSettings(request);
    }

    @Operation(summary = "Issue a gift card", description = "The code is in this response only; with sendEmail it is "
            + "also emailed to recipientEmail")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Issued"),
            @ApiResponse(responseCode = "400", description = "Invalid value")
    })
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping
    public IssuedGiftCardResponse issue(@Valid @RequestBody IssueGiftCardRequest request) {
        return service.issue(request);
    }

    @Operation(summary = "Gift cards", description = "Newest first. q matches the recipient email or the last 4 of the code")
    @ApiResponse(responseCode = "200", description = "A page of cards")
    @GetMapping
    public PageResponse<GiftCardResponse> list(@RequestParam(required = false) GiftCardStatus status,
                                               @RequestParam(required = false) String q,
                                               @RequestParam(defaultValue = "0") @Min(0) int page,
                                               @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.list(status, q, page, size);
    }

    @Operation(summary = "One gift card")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The card"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    @GetMapping("/{giftCardId}")
    public GiftCardResponse get(@PathVariable String giftCardId) {
        return service.get(giftCardId);
    }

    @Operation(summary = "Disable a gift card", description = "Only an unused card. It cannot be turned back on")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Disabled"),
            @ApiResponse(responseCode = "409", description = "Already used or disabled")
    })
    @PostMapping("/{giftCardId}/disable")
    public GiftCardResponse disable(@PathVariable String giftCardId, @Valid @RequestBody DisableGiftCardRequest request) {
        return service.disable(giftCardId, request.reason());
    }

    @Operation(summary = "Refund a bought gift card", description = "Only while its card is unused: the card is "
            + "disabled and PayPal refunds the buyer in full")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Refunded"),
            @ApiResponse(responseCode = "409", description = "Not paid, or the card was already used"),
            @ApiResponse(responseCode = "422", description = "PayPal refused the refund")
    })
    @PostMapping("/purchases/{purchaseId}/refund")
    public GiftCardPurchaseResponse refund(@PathVariable String purchaseId) {
        return purchaseService.refund(purchaseId);
    }
}
