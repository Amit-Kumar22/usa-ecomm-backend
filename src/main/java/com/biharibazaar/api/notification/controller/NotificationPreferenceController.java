package com.biharibazaar.api.notification.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.notification.dto.NotificationPreferencesRequest;
import com.biharibazaar.api.notification.dto.NotificationPreferencesResponse;
import com.biharibazaar.api.notification.service.NotificationPreferenceService;
import com.biharibazaar.api.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Customer: notification preferences", description = "Order and account emails are always sent. Marketing "
        + "email (offers, cart reminders) needs consent; it is the same setting as PUT /me/marketing-consent.")
@RestController
@RequestMapping(ApiPaths.V1 + "/me/notification-preferences")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not signed in")
})
public class NotificationPreferenceController {

    private final NotificationPreferenceService service;

    @Operation(summary = "Get my notification preferences")
    @ApiResponse(responseCode = "200", description = "Current choices")
    @GetMapping
    public NotificationPreferencesResponse get() {
        return service.get(CurrentUser.publicId());
    }

    @Operation(summary = "Change my notification preferences", description = "Send every field. Consent changes are "
            + "timestamped.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Saved"),
            @ApiResponse(responseCode = "400", description = "Validation failed, or SMS without a phone number on the profile")
    })
    @PutMapping
    public NotificationPreferencesResponse update(@Valid @RequestBody NotificationPreferencesRequest request) {
        return service.update(CurrentUser.publicId(), request);
    }
}
