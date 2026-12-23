package com.biharibazaar.api.auth.service;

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
import com.biharibazaar.api.common.web.ClientInfo;

/**
 * Registration, sign-in and credential management.
 *
 * <p>Endpoints that take an email but no secret ({@link #resendVerificationCode},
 * {@link #requestPasswordReset}) behave the same whether or not the account exists, so they cannot be
 * used to discover registered emails.
 */
public interface AuthService {

    RegistrationResponse register(RegisterRequest request);

    AuthTokensResponse verifyEmail(VerifyEmailRequest request, ClientInfo client);

    void resendVerificationCode(EmailRequest request);

    AuthTokensResponse login(LoginRequest request, ClientInfo client);

    /**
     * Guest (quick) checkout: emails a 6-digit sign-in code. Creates a password-less account when the email
     * is new. Says nothing about whether the email was known; staff and blocked accounts get no code.
     */
    void requestEmailCode(EmailCodeRequest request);

    /**
     * Signs in with an emailed code from {@link #requestEmailCode}. Confirms the email on first use.
     */
    AuthTokensResponse signInWithEmailCode(VerifyEmailRequest request, ClientInfo client);

    AuthTokensResponse signInWithGoogle(GoogleSignInRequest request, ClientInfo client);

    AuthTokensResponse refresh(RefreshTokenRequest request, ClientInfo client);

    void logout(RefreshTokenRequest request);

    void logoutAll(String userPublicId);

    void requestPasswordReset(EmailRequest request, ClientInfo client);

    void resetPassword(ResetPasswordRequest request);

    /**
     * Changes the password, ends every existing session and returns a fresh session for the caller.
     */
    AuthTokensResponse changePassword(String userPublicId, ChangePasswordRequest request, ClientInfo client);
}
