package com.biharibazaar.api.subscription.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.security.CurrentUser;
import com.biharibazaar.api.subscription.dto.PlanResponse;
import com.biharibazaar.api.subscription.dto.SubscribeRequest;
import com.biharibazaar.api.subscription.dto.SubscriptionResponse;
import com.biharibazaar.api.subscription.service.SubscriptionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Subscription boxes", description = "On each box date the items go into the cart with a personal "
        + "coupon, and the customer is emailed to check out. No card is stored or charged automatically")
@RestController
@RequiredArgsConstructor
public class SubscriptionController {

    private final SubscriptionService service;

    @Operation(summary = "Plans", description = "Empty when subscriptions are off")
    @ApiResponse(responseCode = "200", description = "Active plans with today's box price")
    @GetMapping(ApiPaths.PUBLIC + "/subscription-plans")
    public List<PlanResponse> plans() {
        return service.activePlans();
    }

    @Operation(summary = "One plan")
    @ApiResponse(responseCode = "200", description = "The plan")
    @ApiResponse(responseCode = "404", description = "Not found or not offered")
    @GetMapping(ApiPaths.PUBLIC + "/subscription-plans/{slug}")
    public PlanResponse plan(@PathVariable String slug) {
        return service.activePlan(slug);
    }

    @Operation(summary = "Subscribe to a plan")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Subscribed; the first box is prepared on firstBoxOn"),
            @ApiResponse(responseCode = "401", description = "Not signed in"),
            @ApiResponse(responseCode = "404", description = "Unknown plan"),
            @ApiResponse(responseCode = "409", description = "Too many subscriptions"),
            @ApiResponse(responseCode = "422", description = "Subscriptions are off")
    })
    @PreAuthorize("isAuthenticated()")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping(ApiPaths.V1 + "/me/subscriptions")
    public SubscriptionResponse subscribe(@Valid @RequestBody SubscribeRequest request) {
        return service.subscribe(CurrentUser.publicId(), request);
    }

    @Operation(summary = "My subscriptions", description = "With recent boxes and their coupon codes")
    @ApiResponse(responseCode = "200", description = "Newest first")
    @ApiResponse(responseCode = "401", description = "Not signed in")
    @PreAuthorize("isAuthenticated()")
    @GetMapping(ApiPaths.V1 + "/me/subscriptions")
    public List<SubscriptionResponse> mine() {
        return service.mine(CurrentUser.publicId());
    }

    @Operation(summary = "Pause my subscription", description = "No boxes until resumed")
    @ApiResponse(responseCode = "200", description = "Paused")
    @ApiResponse(responseCode = "404", description = "Not found")
    @ApiResponse(responseCode = "409", description = "Cancelled")
    @PreAuthorize("isAuthenticated()")
    @PostMapping(ApiPaths.V1 + "/me/subscriptions/{subscriptionId}/pause")
    public SubscriptionResponse pause(@PathVariable String subscriptionId) {
        return service.change(CurrentUser.publicId(), subscriptionId, "pause");
    }

    @Operation(summary = "Resume my subscription", description = "A missed box date moves to today")
    @ApiResponse(responseCode = "200", description = "Active again")
    @ApiResponse(responseCode = "404", description = "Not found")
    @ApiResponse(responseCode = "409", description = "Cancelled")
    @ApiResponse(responseCode = "422", description = "The plan is not offered now")
    @PreAuthorize("isAuthenticated()")
    @PostMapping(ApiPaths.V1 + "/me/subscriptions/{subscriptionId}/resume")
    public SubscriptionResponse resume(@PathVariable String subscriptionId) {
        return service.change(CurrentUser.publicId(), subscriptionId, "resume");
    }

    @Operation(summary = "Skip my next box", description = "Moves the next box date by one interval")
    @ApiResponse(responseCode = "200", description = "Skipped")
    @ApiResponse(responseCode = "404", description = "Not found")
    @ApiResponse(responseCode = "409", description = "Cancelled")
    @PreAuthorize("isAuthenticated()")
    @PostMapping(ApiPaths.V1 + "/me/subscriptions/{subscriptionId}/skip")
    public SubscriptionResponse skip(@PathVariable String subscriptionId) {
        return service.change(CurrentUser.publicId(), subscriptionId, "skip");
    }

    @Operation(summary = "Cancel my subscription", description = "Cannot be undone; subscribe again instead")
    @ApiResponse(responseCode = "200", description = "Cancelled")
    @ApiResponse(responseCode = "404", description = "Not found")
    @ApiResponse(responseCode = "409", description = "Already cancelled")
    @PreAuthorize("isAuthenticated()")
    @PostMapping(ApiPaths.V1 + "/me/subscriptions/{subscriptionId}/cancel")
    public SubscriptionResponse cancel(@PathVariable String subscriptionId) {
        return service.change(CurrentUser.publicId(), subscriptionId, "cancel");
    }
}
