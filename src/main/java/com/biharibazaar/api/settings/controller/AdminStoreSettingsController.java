package com.biharibazaar.api.settings.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.settings.dto.StoreSettingsRequest;
import com.biharibazaar.api.settings.dto.StoreSettingsResponse;
import com.biharibazaar.api.settings.service.StoreSettingsService;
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

@Tag(name = "Admin: store settings", description = "Minimum order, free shipping, stock hold time and support contacts. "
        + "Roles: ADMIN, SUPER_ADMIN")
@RestController
@RequestMapping(ApiPaths.ADMIN + "/store-settings")
@PreAuthorize(Role.HAS_ADMIN)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "403", description = "Requires ADMIN or SUPER_ADMIN")
})
public class AdminStoreSettingsController {

    private final StoreSettingsService service;

    @Operation(summary = "Get the store settings", description = "saved=false shows the server defaults in force")
    @ApiResponse(responseCode = "200", description = "The settings")
    @GetMapping
    public StoreSettingsResponse get() {
        return service.get();
    }

    @Operation(summary = "Save the store settings", description = "Applies to new checkouts at once. Placed orders "
            + "keep their terms.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Saved"),
            @ApiResponse(responseCode = "400", description = "Validation failed")
    })
    @PutMapping
    public StoreSettingsResponse update(@Valid @RequestBody StoreSettingsRequest request) {
        return service.update(request);
    }
}
