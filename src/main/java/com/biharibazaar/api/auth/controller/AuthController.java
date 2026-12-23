package com.biharibazaar.api.auth.controller;

import com.biharibazaar.api.auth.dto.AuthTokensResponse;
import com.biharibazaar.api.auth.dto.ChangePasswordRequest;
import com.biharibazaar.api.auth.dto.EmailCodeRequest;
import com.biharibazaar.api.auth.dto.EmailRequest;
import com.biharibazaar.api.auth.dto.GoogleSignInRequest;
import com.biharibazaar.api.auth.dto.LoginRequest;
import com.biharibazaar.api.auth.dto.RefreshTokenRequest;
import com.biharibazaar.api.auth.dto.RegisterRequest;
import com.biharibazaar.api.auth.dto.RegistrationResponse;
import com.biharibazaar.api.auth.dto.ResetPasswordRequest;
import com.biharibazaar.api.auth.dto.VerifyEmailRequest;
import com.biharibazaar.api.auth.service.AuthService;
import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.ApiResponse;
import com.biharibazaar.api.common.web.ClientInfo;
import com.biharibazaar.api.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Auth", description = "Registration, sign-in, tokens and passwords")
@RestController
@RequestMapping(AuthController.BASE_PATH)
@RequiredArgsConstructor
public class AuthController {

    public static final String BASE_PATH = ApiPaths.V1 + "/auth";

    /**
     * Endpoints reachable without an access token. Also used by the security configuration.
     */
    public static final String[] PUBLIC_PATHS = {
            BASE_PATH + "/register", BASE_PATH + "/verify-email", BASE_PATH + "/resend-otp",
            BASE_PATH + "/login", BASE_PATH + "/google", BASE_PATH + "/email-code", BASE_PATH + "/email-code/verify", BASE_PATH + "/refresh", BASE_PATH + "/logout",
            BASE_PATH + "/forgot-password", BASE_PATH + "/reset-password"
    };

    private static final String ACCEPTED_MESSAGE =
            "If an eligible account exists for this email, we have sent it a message.";

    private final AuthService authService;

    @Operation(summary = "Register with email and password",
            description = "Creates a PENDING_VERIFICATION account and emails a 6-digit code (valid 10 minutes).")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Registered; verification code sent"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed (password policy, email format)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "EMAIL_ALREADY_REGISTERED"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "Rate limited")
    })
    @SecurityRequirements
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public RegistrationResponse register(@Valid @RequestBody RegisterRequest request) {
        return authService.register(request);
    }

    @Operation(summary = "Verify email with the 6-digit code",
            description = "Activates the account and signs the user in. 5 wrong attempts invalidate the code.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Verified; session issued"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "EMAIL_ALREADY_VERIFIED"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "422", description = "INVALID_OTP, OTP_EXPIRED or OTP_ATTEMPTS_EXCEEDED"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "Rate limited")
    })
    @SecurityRequirements
    @PostMapping("/verify-email")
    public AuthTokensResponse verifyEmail(@Valid @RequestBody VerifyEmailRequest request, HttpServletRequest http) {
        return authService.verifyEmail(request, ClientInfo.from(http));
    }

    @Operation(summary = "Send a new verification code",
            description = "60-second cool-down between codes and at most 5 codes per hour. Always 202 for unknown emails.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "202", description = "Accepted"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "Cool-down active (see Retry-After)")
    })
    @SecurityRequirements
    @PostMapping("/resend-otp")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ApiResponse resendOtp(@Valid @RequestBody EmailRequest request) {
        authService.resendVerificationCode(request);
        return ApiResponse.of(ACCEPTED_MESSAGE);
    }

    @Operation(summary = "Guest checkout: email me a sign-in code",
            description = "Emails a 6-digit code (valid 10 minutes) for signing in without a password. A new email gets "
                    + "a password-less customer account, so all order, payment and tracking endpoints work as usual. "
                    + "Always 202, whether or not the email is known. Same cool-down and hourly cap as resend-otp.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "202", description = "Accepted"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "Cool-down active (see Retry-After)")
    })
    @SecurityRequirements
    @PostMapping("/email-code")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ApiResponse requestEmailCode(@Valid @RequestBody EmailCodeRequest request) {
        authService.requestEmailCode(request);
        return ApiResponse.of(ACCEPTED_MESSAGE);
    }

    @Operation(summary = "Guest checkout: sign in with the emailed code",
            description = "Returns a session like login. Confirms the email on first use. 5 wrong attempts invalidate the "
                    + "code. Add a password later with change-password (no current password needed) or forgot-password.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Signed in"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "ACCOUNT_BLOCKED"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "422", description = "INVALID_OTP, OTP_EXPIRED or OTP_ATTEMPTS_EXCEEDED"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "Rate limited")
    })
    @SecurityRequirements
    @PostMapping("/email-code/verify")
    public AuthTokensResponse signInWithEmailCode(@Valid @RequestBody VerifyEmailRequest request, HttpServletRequest http) {
        return authService.signInWithEmailCode(request, ClientInfo.from(http));
    }

    @Operation(summary = "Sign in with email and password",
            description = "Returns a 15-minute access token and a 30-day single-use refresh token. "
                    + "5 consecutive wrong passwords lock the account for 15 minutes.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Signed in"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "INVALID_CREDENTIALS"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "EMAIL_NOT_VERIFIED or ACCOUNT_BLOCKED"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "423", description = "ACCOUNT_LOCKED (see Retry-After)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "Rate limited")
    })
    @SecurityRequirements
    @PostMapping("/login")
    public AuthTokensResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        return authService.login(request, ClientInfo.from(http));
    }

    @Operation(summary = "Sign in with Google",
            description = "Verifies a Google ID token server-side. Creates the account on first sign-in "
                    + "or links Google to an existing account with the same email.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Signed in"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "INVALID_GOOGLE_TOKEN"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "ACCOUNT_BLOCKED"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Email linked to another Google account"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", description = "Google sign-in not enabled")
    })
    @SecurityRequirements
    @PostMapping("/google")
    public AuthTokensResponse google(@Valid @RequestBody GoogleSignInRequest request, HttpServletRequest http) {
        return authService.signInWithGoogle(request, ClientInfo.from(http));
    }

    @Operation(summary = "Exchange a refresh token for a new session",
            description = "Rotates the refresh token. Re-using an old refresh token ends every session of that sign-in.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "New tokens"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "INVALID_TOKEN or REFRESH_TOKEN_REUSED")
    })
    @SecurityRequirements
    @PostMapping("/refresh")
    public AuthTokensResponse refresh(@Valid @RequestBody RefreshTokenRequest request, HttpServletRequest http) {
        return authService.refresh(request, ClientInfo.from(http));
    }

    @Operation(summary = "Sign out of this device", description = "Revokes the given refresh token. Idempotent.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "204", description = "Signed out")
    @SecurityRequirements
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody RefreshTokenRequest request) {
        authService.logout(request);
    }

    @Operation(summary = "Sign out of all devices", description = "Revokes every refresh token of the caller.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "204", description = "All sessions ended"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Not authenticated")
    })
    @PostMapping("/logout-all")
    @PreAuthorize("isAuthenticated()")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logoutAll() {
        authService.logoutAll(CurrentUser.publicId());
    }

    @Operation(summary = "Request a password reset email",
            description = "Emails a single-use link valid for 30 minutes. Always 202, whether or not the email is registered.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "202", description = "Accepted")
    @SecurityRequirements
    @PostMapping("/forgot-password")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ApiResponse forgotPassword(@Valid @RequestBody EmailRequest request, HttpServletRequest http) {
        authService.requestPasswordReset(request, ClientInfo.from(http));
        return ApiResponse.of(ACCEPTED_MESSAGE);
    }

    @Operation(summary = "Set a new password using an emailed token",
            description = "Used for password resets and for accepting staff invitations. Ends all existing sessions.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "204", description = "Password set"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Password policy not met"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "422", description = "INVALID_RESET_TOKEN")
    })
    @SecurityRequirements
    @PostMapping("/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
    }

    @Operation(summary = "Change password",
            description = "Ends all other sessions and returns a fresh session for this device.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Password changed; new tokens"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Password policy not met"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Not authenticated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "422", description = "CURRENT_PASSWORD_INCORRECT")
    })
    @PostMapping("/change-password")
    @PreAuthorize("isAuthenticated()")
    public AuthTokensResponse changePassword(@Valid @RequestBody ChangePasswordRequest request, HttpServletRequest http) {
        return authService.changePassword(CurrentUser.publicId(), request, ClientInfo.from(http));
    }
}
