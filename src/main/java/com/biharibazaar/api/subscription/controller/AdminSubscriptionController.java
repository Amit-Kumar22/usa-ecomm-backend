package com.biharibazaar.api.subscription.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.security.CurrentUser;
import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.subscription.domain.SubscriptionStatus;
import com.biharibazaar.api.subscription.dto.BoxRunResponse;
import com.biharibazaar.api.subscription.dto.PlanRequest;
import com.biharibazaar.api.subscription.dto.PlanResponse;
import com.biharibazaar.api.subscription.dto.SubscriptionResponse;
import com.biharibazaar.api.subscription.dto.SubscriptionSettingsRequest;
import com.biharibazaar.api.subscription.dto.SubscriptionSettingsResponse;
import com.biharibazaar.api.subscription.service.BoxMaker;
import com.biharibazaar.api.subscription.service.SubscriptionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Slf4j
@Tag(name = "Admin: subscription boxes", description = "Plans, subscribers and settings. Boxes are prepared every "
        + "hour for subscriptions that are due. Changes: ADMIN and SUPER_ADMIN; viewing: also SUPPORT.")
@RestController
@Validated
@RequestMapping(ApiPaths.ADMIN + "/subscriptions")
@PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not signed in"),
        @ApiResponse(responseCode = "403", description = "Wrong role")
})
public class AdminSubscriptionController {

    private final SubscriptionService service;
    private final BoxMaker boxMaker;

    @Operation(summary = "Subscription settings")
    @ApiResponse(responseCode = "200", description = "The settings")
    @GetMapping("/settings")
    public SubscriptionSettingsResponse settings() {
        return service.settings();
    }

    @Operation(summary = "Change subscription settings", description = "Send every field. Turning off stops new "
            + "subscribers and new boxes")
    @ApiResponse(responseCode = "200", description = "Saved")
    @PutMapping("/settings")
    public SubscriptionSettingsResponse updateSettings(@Valid @RequestBody SubscriptionSettingsRequest request) {
        return service.updateSettings(request);
    }

    @Operation(summary = "All plans")
    @ApiResponse(responseCode = "200", description = "By name")
    @GetMapping("/plans")
    public List<PlanResponse> plans() {
        return service.allPlans();
    }

    @Operation(summary = "Create a plan")
    @ApiResponse(responseCode = "201", description = "Created")
    @ApiResponse(responseCode = "400", description = "Unknown variant or invalid value")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping("/plans")
    public PlanResponse createPlan(@Valid @RequestBody PlanRequest request) {
        return service.createPlan(request);
    }

    @Operation(summary = "Change a plan", description = "Send every field. Applies to the next boxes. Deactivating "
            + "pauses its subscriptions when their next box is due")
    @ApiResponse(responseCode = "200", description = "Saved")
    @ApiResponse(responseCode = "404", description = "Not found")
    @PutMapping("/plans/{planId}")
    public PlanResponse updatePlan(@PathVariable String planId, @Valid @RequestBody PlanRequest request) {
        return service.updatePlan(planId, request);
    }

    @Operation(summary = "Subscriptions", description = "Newest first")
    @ApiResponse(responseCode = "200", description = "A page")
    @GetMapping
    public PageResponse<SubscriptionResponse> list(@RequestParam(required = false) SubscriptionStatus status,
                                                   @RequestParam(defaultValue = "0") @Min(0) int page,
                                                   @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.list(status, page, size);
    }

    @Operation(summary = "Prepare due boxes now", description = "Normally done every hour")
    @ApiResponse(responseCode = "200", description = "How many boxes were prepared")
    @PreAuthorize(Role.HAS_ADMIN)
    @PostMapping("/run")
    public BoxRunResponse run() {
        int done = boxMaker.prepareDue();
        log.info("Subscription boxes prepared by {}: {}", CurrentUser.publicId(), done);
        return new BoxRunResponse(done);
    }
}
