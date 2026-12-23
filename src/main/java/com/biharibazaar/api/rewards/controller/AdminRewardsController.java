package com.biharibazaar.api.rewards.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.rewards.domain.RewardKind;
import com.biharibazaar.api.rewards.dto.RewardAdjustmentRequest;
import com.biharibazaar.api.rewards.dto.RewardTransactionResponse;
import com.biharibazaar.api.rewards.dto.RewardsResponse;
import com.biharibazaar.api.rewards.dto.RewardsSettingsRequest;
import com.biharibazaar.api.rewards.dto.RewardsSettingsResponse;
import com.biharibazaar.api.rewards.service.RewardsService;
import com.biharibazaar.api.security.Role;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Admin: rewards", description = "Points, store credit and referral rules, and customer balances. "
        + "Settings and adjustments: ADMIN and SUPER_ADMIN; viewing a customer: also SUPPORT.")
@RestController
@Validated
@RequestMapping(ApiPaths.ADMIN + "/rewards")
@PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not signed in"),
        @ApiResponse(responseCode = "403", description = "Wrong role")
})
public class AdminRewardsController {

    private final RewardsService service;

    @Operation(summary = "Rewards settings")
    @ApiResponse(responseCode = "200", description = "The rules")
    @GetMapping("/settings")
    public RewardsSettingsResponse settings() {
        return service.settings();
    }

    @Operation(summary = "Change rewards settings", description = "Send every field. Changes apply to new checkouts")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Saved"),
            @ApiResponse(responseCode = "400", description = "Invalid value")
    })
    @PutMapping("/settings")
    public RewardsSettingsResponse updateSettings(@Valid @RequestBody RewardsSettingsRequest request) {
        return service.updateSettings(request);
    }

    @Operation(summary = "A customer's rewards")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Balances"),
            @ApiResponse(responseCode = "404", description = "No such customer")
    })
    @GetMapping("/customers/{userId}")
    public RewardsResponse customer(@PathVariable String userId) {
        return service.customer(userId);
    }

    @Operation(summary = "A customer's rewards history")
    @ApiResponse(responseCode = "200", description = "A page of changes")
    @GetMapping("/customers/{userId}/history")
    public PageResponse<RewardTransactionResponse> history(@PathVariable String userId,
                                                           @RequestParam(required = false) RewardKind kind,
                                                           @RequestParam(defaultValue = "0") @Min(0) int page,
                                                           @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.customerHistory(userId, kind, page, size);
    }

    @Operation(summary = "Add or take points or store credit", description = "The note is shown to the customer")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Done"),
            @ApiResponse(responseCode = "400", description = "Zero or fractional points"),
            @ApiResponse(responseCode = "404", description = "No such customer"),
            @ApiResponse(responseCode = "422", description = "Would go below zero")
    })
    @PostMapping("/customers/{userId}/adjust")
    public RewardsResponse adjust(@PathVariable String userId, @Valid @RequestBody RewardAdjustmentRequest request) {
        return service.adjust(userId, request);
    }
}
