package com.biharibazaar.api.auth.service;

import com.biharibazaar.api.auth.config.AuthProperties;
import com.biharibazaar.api.auth.domain.OtpCode;
import com.biharibazaar.api.auth.domain.OtpPurpose;
import com.biharibazaar.api.auth.repository.OtpCodeRepository;
import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ApiException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.TooManyRequestsException;
import com.biharibazaar.api.security.TokenHasher;
import com.biharibazaar.api.user.domain.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Issues and checks 6-digit email verification codes.
 *
 * <ul>
 *     <li>Codes expire after {@code app.auth.otp.ttl} and allow {@code max-attempts} wrong guesses.</li>
 *     <li>A new code supersedes earlier ones.</li>
 *     <li>Issuing is limited by a cool-down between sends and a per-hour cap, both answered with 429 + Retry-After.</li>
 * </ul>
 * The stored hash binds the code to the user ({@code HMAC(publicId:code)}).
 */
@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY, noRollbackFor = ApiException.class)
public class EmailVerificationService {

    private static final int CODE_DIGITS = 6;
    private static final Duration SEND_WINDOW = Duration.ofHours(1);

    private final OtpCodeRepository otpCodeRepository;
    private final TokenHasher tokenHasher;
    private final AuthProperties authProperties;
    private final Clock clock;

    public IssuedCode issue(User user) {
        AuthProperties.Otp settings = authProperties.otp();
        Instant now = Instant.now(clock);

        otpCodeRepository.findFirstByUserAndPurposeOrderByCreatedAtDesc(user, OtpPurpose.EMAIL_VERIFICATION)
                .ifPresent(latest -> {
                    Instant allowedAt = latest.getCreatedAt().plus(settings.resendCooldown());
                    if (now.isBefore(allowedAt)) {
                        throw new TooManyRequestsException("Please wait before requesting another code.",
                                Duration.between(now, allowedAt));
                    }
                });
        List<OtpCode> recent = otpCodeRepository.findByUserAndPurposeAndCreatedAtAfterOrderByCreatedAtAsc(
                user, OtpPurpose.EMAIL_VERIFICATION, now.minus(SEND_WINDOW));
        if (recent.size() >= settings.maxSendsPerHour()) {
            Instant allowedAt = recent.getFirst().getCreatedAt().plus(SEND_WINDOW);
            throw new TooManyRequestsException("Too many codes requested. Try again later.",
                    Duration.between(now, allowedAt));
        }

        otpCodeRepository.findByUserAndPurposeAndConsumedAtIsNullAndSupersededAtIsNull(user, OtpPurpose.EMAIL_VERIFICATION)
                .forEach(previous -> previous.supersede(now));

        String code = tokenHasher.newNumericCode(CODE_DIGITS);
        Instant expiresAt = now.plus(settings.ttl());
        otpCodeRepository.save(new OtpCode(user, OtpPurpose.EMAIL_VERIFICATION,
                tokenHasher.hash(bind(user, code)), settings.maxAttempts(), expiresAt));
        return new IssuedCode(code, expiresAt, settings.ttl());
    }

    /**
     * Consumes the code when correct; otherwise counts the attempt. Callers must not roll back on the
     * thrown exception, or the attempt counter would not advance.
     */
    public void verify(User user, String code) {
        Instant now = Instant.now(clock);
        OtpCode otp = otpCodeRepository.findFirstByUserAndPurposeOrderByCreatedAtDesc(user, OtpPurpose.EMAIL_VERIFICATION)
                .filter(candidate -> candidate.getConsumedAt() == null && candidate.getSupersededAt() == null)
                .orElseThrow(() -> new BusinessRuleException(ErrorCode.OTP_EXPIRED,
                        "There is no active verification code. Request a new one."));
        if (otp.isExpired(now)) {
            throw new BusinessRuleException(ErrorCode.OTP_EXPIRED, "The verification code has expired. Request a new one.");
        }
        if (otp.attemptsExhausted()) {
            throw new BusinessRuleException(ErrorCode.OTP_ATTEMPTS_EXCEEDED,
                    "Too many incorrect attempts. Request a new code.");
        }
        if (!tokenHasher.matches(bind(user, code), otp.getCodeHash())) {
            otp.recordFailedAttempt();
            if (otp.attemptsExhausted()) {
                throw new BusinessRuleException(ErrorCode.OTP_ATTEMPTS_EXCEEDED,
                        "Too many incorrect attempts. Request a new code.");
            }
            throw new BusinessRuleException(ErrorCode.INVALID_OTP,
                    "The verification code is incorrect. " + otp.remainingAttempts() + " attempt(s) left.");
        }
        otp.consume(now);
    }

    private static String bind(User user, String code) {
        return user.getPublicId() + ':' + code;
    }

    public record IssuedCode(String code, Instant expiresAt, Duration validity) {

        @Override
        public String toString() {
            return "IssuedCode[expiresAt=" + expiresAt + "]";
        }
    }
}
