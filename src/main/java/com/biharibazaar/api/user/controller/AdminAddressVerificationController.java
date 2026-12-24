package com.biharibazaar.api.user.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.security.CurrentUser;
import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.user.dto.AddressVerificationSettingsRequest;
import com.biharibazaar.api.user.dto.AddressVerificationSettingsResponse;
import com.biharibazaar.api.user.dto.UspsTestResponse;
import com.biharibazaar.api.user.verification.AddressVerifier;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Admin: address check (USPS)", description = "Turn the address check on or off and test the "
        + "connection. Needs USPS_CLIENT_ID/USPS_CLIENT_SECRET (or SMARTY_AUTH_ID/SMARTY_AUTH_TOKEN for testing) on "
        + "the server. Changes: ADMIN and SUPER_ADMIN; viewing: also SUPPORT.")
@RestController
@RequestMapping(ApiPaths.ADMIN + "/address-verification")
@PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not signed in"),
        @ApiResponse(responseCode = "403", description = "Wrong role")
})
public class AdminAddressVerificationController {

    private final AddressVerifier verifier;

    @Operation(summary = "Address check settings")
    @ApiResponse(responseCode = "200", description = "The settings, and whether USPS credentials are set")
    @GetMapping("/settings")
    public AddressVerificationSettingsResponse settings() {
        return verifier.settings();
    }

    @Operation(summary = "Change address check settings", description = "Send both fields")
    @ApiResponse(responseCode = "200", description = "Saved")
    @PreAuthorize(Role.HAS_ADMIN)
    @PutMapping("/settings")
    public AddressVerificationSettingsResponse update(@Valid @RequestBody AddressVerificationSettingsRequest request) {
        return verifier.updateSettings(request, CurrentUser.publicId());
    }

    @Operation(summary = "Test the address check connection",
            description = "Looks up ZIP 10001 with the configured service (USPS or Smarty). Works even while the "
                    + "check is off")
    @ApiResponse(responseCode = "200", description = "ok and a message")
    @PreAuthorize(Role.HAS_ADMIN)
    @PostMapping("/test")
    public UspsTestResponse test() {
        return verifier.test();
    }
}
