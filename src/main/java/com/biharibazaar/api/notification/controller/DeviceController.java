package com.biharibazaar.api.notification.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.notification.dto.DeviceRegistrationRequest;
import com.biharibazaar.api.notification.dto.DeviceResponse;
import com.biharibazaar.api.notification.dto.DeviceUnregisterRequest;
import com.biharibazaar.api.notification.service.DeviceService;
import com.biharibazaar.api.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Customer: push devices", description = "The Android app registers its Firebase Cloud Messaging token after "
        + "sign-in and whenever Firebase gives it a new one (onNewToken), and unregisters it on sign-out.")
@RestController
@RequestMapping(ApiPaths.V1 + "/me/devices")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not signed in")
})
public class DeviceController {

    private final DeviceService service;

    @Operation(summary = "Register this device for push", description = "Safe to repeat. A token that belonged to "
            + "another account moves to you. At most 10 devices per account; the oldest are forgotten.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Registered"),
            @ApiResponse(responseCode = "400", description = "Validation failed")
    })
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DeviceResponse register(@Valid @RequestBody DeviceRegistrationRequest request) {
        return service.register(CurrentUser.publicId(), request);
    }

    @Operation(summary = "Unregister this device", description = "Call on sign-out, before the access token is "
            + "dropped. Unknown tokens are ignored.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Removed"),
            @ApiResponse(responseCode = "400", description = "Validation failed")
    })
    @PostMapping("/unregister")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unregister(@Valid @RequestBody DeviceUnregisterRequest request) {
        service.unregister(CurrentUser.publicId(), request);
    }
}
