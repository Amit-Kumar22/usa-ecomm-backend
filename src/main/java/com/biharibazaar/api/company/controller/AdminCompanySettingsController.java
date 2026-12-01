package com.biharibazaar.api.company.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.company.dto.CompanySettingsRequest;
import com.biharibazaar.api.company.dto.CompanySettingsResponse;
import com.biharibazaar.api.company.service.CompanySettingsService;
import com.biharibazaar.api.security.Role;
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

@Tag(name = "Admin: company settings", description = "Exporter details for invoices. Roles: ADMIN, SUPER_ADMIN")
@RestController
@RequestMapping(ApiPaths.ADMIN + "/company-settings")
@PreAuthorize(Role.HAS_ADMIN)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "403", description = "Requires ADMIN or SUPER_ADMIN")
})
public class AdminCompanySettingsController {

    private final CompanySettingsService service;

    @Operation(summary = "Get the company settings")
    @ApiResponse(responseCode = "200", description = "The settings, or configured=false")
    @GetMapping
    public CompanySettingsResponse get() {
        return service.get();
    }

    @Operation(summary = "Save the company settings", description = "Documents that were already made do not change.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Saved"),
            @ApiResponse(responseCode = "400", description = "Validation failed")
    })
    @PutMapping
    public CompanySettingsResponse update(@Valid @RequestBody CompanySettingsRequest request) {
        return service.update(request);
    }
}
