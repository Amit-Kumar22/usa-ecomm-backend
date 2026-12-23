package com.biharibazaar.api.auth.service;

import com.biharibazaar.api.auth.config.AuthProperties;
import com.biharibazaar.api.auth.domain.PasswordResetToken;
import com.biharibazaar.api.auth.domain.RevocationReason;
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
import com.biharibazaar.api.auth.google.GoogleIdTokenVerifier;
import com.biharibazaar.api.auth.google.GoogleIdentity;
import com.biharibazaar.api.common.error.ApiException;
import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.ForbiddenException;
import com.biharibazaar.api.common.error.UnauthorizedException;
import com.biharibazaar.api.common.web.ClientInfo;
import com.biharibazaar.api.notification.NotificationService;
import com.biharibazaar.api.notification.NotificationService.Recipient;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.domain.UserStatus;
import com.biharibazaar.api.user.repository.UserRepository;
import com.biharibazaar.api.user.service.UserLookup;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@Slf4j
@Service
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;
    private final UserLookup userLookup;
    private final SessionService sessionService;
    private final EmailVerificationService emailVerificationService;
    private final PasswordResetService passwordResetService;
    private final GoogleIdTokenVerifier googleIdTokenVerifier;
    private final NotificationService notificationService;
    private final PasswordEncoder passwordEncoder;
    private final AuthProperties authProperties;
    private final Clock clock;
    /**
     * Hash compared against when the account does not exist, so response time does not reveal whether
     * an email is registered.
     */
    private final String timingEqualizerHash;

    public AuthServiceImpl(UserRepository userRepository, UserLookup userLookup, SessionService sessionService,
                           EmailVerificationService emailVerificationService, PasswordResetService passwordResetService,
                           GoogleIdTokenVerifier googleIdTokenVerifier, NotificationService notificationService,
                           PasswordEncoder passwordEncoder, AuthProperties authProperties, Clock clock) {
        this.userRepository = userRepository;
        this.userLookup = userLookup;
        this.sessionService = sessionService;
        this.emailVerificationService = emailVerificationService;
        this.passwordResetService = passwordResetService;
        this.googleIdTokenVerifier = googleIdTokenVerifier;
        this.notificationService = notificationService;
        this.passwordEncoder = passwordEncoder;
        this.authProperties = authProperties;
        this.clock = clock;
        this.timingEqualizerHash = passwordEncoder.encode("timing-equalizer-" + System.nanoTime());
    }

    @Override
    @Transactional
    public RegistrationResponse register(RegisterRequest request) {
        String email = User.normalizeEmail(request.email());
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException(ErrorCode.EMAIL_ALREADY_REGISTERED,
                    "An account with this email already exists. Sign in or reset your password.");
        }
        Instant now = Instant.now(clock);
        User user = userRepository.save(User.registerWithPassword(email, request.fullName(), request.phone(),
                passwordEncoder.encode(request.password()), Boolean.TRUE.equals(request.marketingOptIn()), now));
        EmailVerificationService.IssuedCode code = emailVerificationService.issue(user);
        Recipient recipient = recipient(user);
        notificationService.sendEmailVerificationCode(recipient, code.code(), code.validity());
        log.info("Registered user {}", user.getPublicId());
        return new RegistrationResponse(user.getPublicId(), user.getEmail(), user.getStatus(), code.expiresAt());
    }

    @Override
    @Transactional(noRollbackFor = ApiException.class)
    public AuthTokensResponse verifyEmail(VerifyEmailRequest request, ClientInfo client) {
        User user = userRepository.findByEmail(User.normalizeEmail(request.email()))
                .filter(found -> found.getStatus() != UserStatus.DELETED)
                .orElseThrow(() -> new BusinessRuleException(ErrorCode.INVALID_OTP, "The verification code is incorrect."));
        if (user.isEmailVerified()) {
            throw new ConflictException(ErrorCode.EMAIL_ALREADY_VERIFIED, "This email is already verified. Sign in instead.");
        }
        requireNotBlocked(user);
        emailVerificationService.verify(user, request.code());
        Instant now = Instant.now(clock);
        user.markEmailVerified(now);
        user.recordSuccessfulLogin(now);
        Recipient recipient = recipient(user);
        notificationService.sendWelcome(recipient);
        return sessionService.start(user, client);
    }

    @Override
    @Transactional
    public void resendVerificationCode(EmailRequest request) {
        Optional<User> pending = userRepository.findByEmail(User.normalizeEmail(request.email()))
                .filter(user -> user.getStatus() == UserStatus.PENDING_VERIFICATION);
        if (pending.isEmpty()) {
            return;
        }
        User user = pending.get();
        EmailVerificationService.IssuedCode code = emailVerificationService.issue(user);
        Recipient recipient = recipient(user);
        notificationService.sendEmailVerificationCode(recipient, code.code(), code.validity());
    }

    /**
     * Same answer for new, known and ineligible emails. A new email gets a pending password-less account so
     * the code can be bound to it, as for {@link #register}.
     */
    @Override
    @Transactional
    public void requestEmailCode(EmailCodeRequest request) {
        String email = User.normalizeEmail(request.email());
        Optional<User> found = userRepository.findByEmail(email);
        User user;
        if (found.isEmpty()) {
            Instant now = Instant.now(clock);
            user = userRepository.save(User.registerPasswordless(email, displayName(request.fullName(), email),
                    Boolean.TRUE.equals(request.marketingOptIn()), now));
            log.info("Created password-less account {} for quick checkout", user.getPublicId());
        } else {
            user = found.get();
            if (user.getStatus() == UserStatus.DELETED || user.getStatus() == UserStatus.BLOCKED || user.isStaff()) {
                return;
            }
        }
        EmailVerificationService.IssuedCode code = emailVerificationService.issue(user);
        notificationService.sendSignInCode(recipient(user), code.code(), code.validity());
    }

    @Override
    @Transactional(noRollbackFor = ApiException.class)
    public AuthTokensResponse signInWithEmailCode(VerifyEmailRequest request, ClientInfo client) {
        User user = userRepository.findByEmail(User.normalizeEmail(request.email()))
                .filter(found -> found.getStatus() != UserStatus.DELETED && !found.isStaff())
                .orElseThrow(() -> new BusinessRuleException(ErrorCode.INVALID_OTP, "The sign-in code is incorrect."));
        requireNotBlocked(user);
        emailVerificationService.verify(user, request.code());
        Instant now = Instant.now(clock);
        boolean firstSignIn = !user.isEmailVerified();
        user.markEmailVerified(now);
        user.recordSuccessfulLogin(now);
        if (firstSignIn) {
            notificationService.sendWelcome(recipient(user));
        }
        return sessionService.start(user, client);
    }

    private static String displayName(String fullName, String email) {
        if (fullName != null && !fullName.isBlank()) {
            return fullName.strip();
        }
        return truncate(email.substring(0, email.indexOf('@')), 120);
    }

    /**
     * Order of checks: unknown account and wrong password are indistinguishable; the lock is checked
     * before the password so a locked account cannot be probed; status (blocked, unverified) is only
     * revealed to callers who know the password.
     */
    @Override
    @Transactional(noRollbackFor = ApiException.class)
    public AuthTokensResponse login(LoginRequest request, ClientInfo client) {
        Optional<User> found = userRepository.findByEmail(User.normalizeEmail(request.email()))
                .filter(user -> user.getStatus() != UserStatus.DELETED);
        if (found.isEmpty() || !found.get().hasPassword()) {
            passwordEncoder.matches(request.password(), timingEqualizerHash);
            throw invalidCredentials();
        }
        User user = found.get();
        Instant now = Instant.now(clock);
        if (user.isLocked(now)) {
            throw new AccountLockedException(Duration.between(now, user.getLockedUntil()));
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            AuthProperties.Lockout lockout = authProperties.lockout();
            if (user.recordFailedLogin(now, lockout.maxFailedAttempts(), lockout.duration())) {
                log.warn("User {} locked for {} after {} failed sign-in attempts", user.getPublicId(),
                        lockout.duration(), lockout.maxFailedAttempts());
                throw new AccountLockedException(lockout.duration());
            }
            throw invalidCredentials();
        }
        requireNotBlocked(user);
        if (user.getStatus() == UserStatus.PENDING_VERIFICATION) {
            throw new ForbiddenException(ErrorCode.EMAIL_NOT_VERIFIED,
                    "Verify your email with the code we sent before signing in. You can request a new code.");
        }
        user.recordSuccessfulLogin(now);
        return sessionService.start(user, client);
    }

    @Override
    @Transactional
    public AuthTokensResponse signInWithGoogle(GoogleSignInRequest request, ClientInfo client) {
        GoogleIdentity identity = googleIdTokenVerifier.verify(request.idToken());
        if (!identity.emailVerified()) {
            throw new UnauthorizedException(ErrorCode.INVALID_GOOGLE_TOKEN, "The Google account email is not verified.");
        }
        Instant now = Instant.now(clock);
        String email = User.normalizeEmail(identity.email());
        Optional<User> bySubject = userRepository.findByGoogleSubject(identity.subject());
        boolean created = false;
        User user;
        if (bySubject.isPresent()) {
            user = bySubject.get();
        } else {
            Optional<User> byEmail = userRepository.findByEmail(email)
                    .filter(existing -> existing.getStatus() != UserStatus.DELETED);
            if (byEmail.isPresent()) {
                user = byEmail.get();
                if (user.getGoogleSubject() != null) {
                    throw new ConflictException("This email is linked to a different Google account.");
                }
                user.linkGoogleAccount(identity.subject(), now);
                log.info("Linked Google account to user {}", user.getPublicId());
            } else {
                String name = identity.name() == null || identity.name().isBlank()
                        ? email.substring(0, email.indexOf('@'))
                        : identity.name();
                user = userRepository.save(User.registerWithGoogle(email, truncate(name, 120), identity.subject(), now));
                created = true;
                log.info("Registered user {} through Google sign-in", user.getPublicId());
            }
        }
        requireNotBlocked(user);
        user.recordSuccessfulLogin(now);
        if (created) {
            Recipient recipient = recipient(user);
            notificationService.sendWelcome(recipient);
        }
        return sessionService.start(user, client);
    }

    @Override
    @Transactional(noRollbackFor = ApiException.class)
    public AuthTokensResponse refresh(RefreshTokenRequest request, ClientInfo client) {
        return sessionService.rotate(request.refreshToken(), client);
    }

    @Override
    @Transactional
    public void logout(RefreshTokenRequest request) {
        sessionService.revoke(request.refreshToken());
    }

    @Override
    @Transactional
    public void logoutAll(String userPublicId) {
        User user = userLookup.requireActiveCaller(userPublicId);
        int revoked = sessionService.revokeAll(user, RevocationReason.LOGOUT_ALL);
        log.info("User {} signed out of {} session(s)", user.getPublicId(), revoked);
    }

    @Override
    @Transactional
    public void requestPasswordReset(EmailRequest request, ClientInfo client) {
        Optional<User> eligible = userRepository.findByEmail(User.normalizeEmail(request.email()))
                .filter(user -> user.getStatus() != UserStatus.DELETED && user.getStatus() != UserStatus.BLOCKED);
        if (eligible.isEmpty()) {
            return;
        }
        User user = eligible.get();
        PasswordResetService.IssuedLink link = passwordResetService.issue(user, PasswordResetToken.Purpose.RESET,
                client.ipAddress());
        Recipient recipient = recipient(user);
        notificationService.sendPasswordReset(recipient, link.token(), link.validity());
    }

    /**
     * A successful reset also proves ownership of the email, so a pending account becomes verified.
     */
    @Override
    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        User user = passwordResetService.consume(request.token());
        if (user.getStatus() == UserStatus.DELETED || user.getStatus() == UserStatus.BLOCKED) {
            throw new BusinessRuleException(ErrorCode.INVALID_RESET_TOKEN,
                    "This link is invalid or has expired. Request a new one.");
        }
        Instant now = Instant.now(clock);
        user.changePassword(passwordEncoder.encode(request.newPassword()), now);
        user.markEmailVerified(now);
        sessionService.revokeAll(user, RevocationReason.PASSWORD_CHANGED);
        Recipient recipient = recipient(user);
        notificationService.sendPasswordChanged(recipient);
        log.info("Password reset completed for user {}", user.getPublicId());
    }

    @Override
    @Transactional
    public AuthTokensResponse changePassword(String userPublicId, ChangePasswordRequest request, ClientInfo client) {
        User user = userLookup.requireActiveCaller(userPublicId);
        if (user.hasPassword() && (request.currentPassword() == null
                || !passwordEncoder.matches(request.currentPassword(), user.getPasswordHash()))) {
            throw new BusinessRuleException(ErrorCode.CURRENT_PASSWORD_INCORRECT, "The current password is incorrect.");
        }
        user.changePassword(passwordEncoder.encode(request.newPassword()), Instant.now(clock));
        sessionService.revokeAll(user, RevocationReason.PASSWORD_CHANGED);
        Recipient recipient = recipient(user);
        notificationService.sendPasswordChanged(recipient);
        return sessionService.start(user, client);
    }

    private static void requireNotBlocked(User user) {
        if (user.getStatus() == UserStatus.BLOCKED) {
            throw new ForbiddenException(ErrorCode.ACCOUNT_BLOCKED, "This account has been blocked. Contact support.");
        }
    }

    private static UnauthorizedException invalidCredentials() {
        return new UnauthorizedException(ErrorCode.INVALID_CREDENTIALS, "The email or password is incorrect.");
    }

    private static Recipient recipient(User user) {
        return new Recipient(user.getEmail(), user.getFullName(), user.getId());
    }

    private static String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
