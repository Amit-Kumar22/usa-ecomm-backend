package com.biharibazaar.api.user.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.security.CurrentUser;
import com.biharibazaar.api.user.dto.AccountDeletionRequest;
import com.biharibazaar.api.user.dto.MarketingConsentRequest;
import com.biharibazaar.api.user.dto.UpdateProfileRequest;
import com.biharibazaar.api.user.dto.UserProfileResponse;
import com.biharibazaar.api.user.service.UserProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Me", description = "The signed-in user's profile and privacy settings")
@RestController
@RequestMapping(ApiPaths.V1 + "/me")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "403", description = "ACCOUNT_BLOCKED")
})
public class MeController {

    private final UserProfileService userProfileService;

    @Operation(summary = "Get my profile")
    @ApiResponse(responseCode = "200", description = "Profile")
    @GetMapping
    public UserProfileResponse get() {
        return userProfileService.getProfile(CurrentUser.publicId());
    }

    @Operation(summary = "Update my name and phone")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Updated profile"),
            @ApiResponse(responseCode = "400", description = "Validation failed")
    })
    @PutMapping
    public UserProfileResponse update(@Valid @RequestBody UpdateProfileRequest request) {
        return userProfileService.updateProfile(CurrentUser.publicId(), request);
    }

    @Operation(summary = "Set marketing email consent", description = "The change is timestamped for consent records.")
    @ApiResponse(responseCode = "200", description = "Updated profile")
    @PutMapping("/marketing-consent")
    public UserProfileResponse marketingConsent(@Valid @RequestBody MarketingConsentRequest request) {
        return userProfileService.updateMarketingConsent(CurrentUser.publicId(), request);
    }

    @Operation(summary = "Delete my account",
            description = "Irreversibly anonymises personal data (profile, addresses) and signs out everywhere. "
                    + "Orders are kept, without personal data, for accounting.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Account deleted"),
            @ApiResponse(responseCode = "422", description = "CURRENT_PASSWORD_INCORRECT, or SUPER_ADMIN account")
    })
    @PostMapping("/account-deletion")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAccount(@Valid @RequestBody AccountDeletionRequest request) {
        userProfileService.deleteAccount(CurrentUser.publicId(), request);
    }
}
