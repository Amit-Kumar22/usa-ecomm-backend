package com.biharibazaar.api.rewards.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.rewards.domain.RewardKind;
import com.biharibazaar.api.rewards.dto.ReferralRequest;
import com.biharibazaar.api.rewards.dto.RewardTransactionResponse;
import com.biharibazaar.api.rewards.dto.RewardsResponse;
import com.biharibazaar.api.rewards.service.RewardsService;
import com.biharibazaar.api.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Rewards", description = "Loyalty points, store credit and referrals. Use points and credit at checkout "
        + "with redeemPoints and useStoreCredit on the preview and the order.")
@RestController
@Validated
@RequestMapping(ApiPaths.V1 + "/me/rewards")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not signed in")
})
public class RewardsController {

    private final RewardsService service;

    @Operation(summary = "My points, store credit and referral code")
    @ApiResponse(responseCode = "200", description = "Balances and rules")
    @GetMapping
    public RewardsResponse mine() {
        return service.mine(CurrentUser.publicId());
    }

    @Operation(summary = "My rewards history", description = "Newest first")
    @ApiResponse(responseCode = "200", description = "A page of changes")
    @GetMapping("/history")
    public PageResponse<RewardTransactionResponse> history(@RequestParam(required = false) RewardKind kind,
                                                           @RequestParam(defaultValue = "0") @Min(0) int page,
                                                           @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.myHistory(CurrentUser.publicId(), kind, page, size);
    }

    @Operation(summary = "Use a friend's referral code", description = "Once, before the first paid order. Both get "
            + "points when the first order that meets the minimum is delivered")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Saved"),
            @ApiResponse(responseCode = "400", description = "Unknown code or your own code"),
            @ApiResponse(responseCode = "409", description = "Already used a code, or already ordered"),
            @ApiResponse(responseCode = "422", description = "Referrals are switched off")
    })
    @PostMapping("/referral")
    public RewardsResponse useReferralCode(@Valid @RequestBody ReferralRequest request) {
        return service.useReferralCode(CurrentUser.publicId(), request.code());
    }
}
