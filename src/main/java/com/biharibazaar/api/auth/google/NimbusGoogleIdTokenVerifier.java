package com.biharibazaar.api.auth.google;

import com.biharibazaar.api.auth.config.AuthProperties;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.ServiceUnavailableException;
import com.biharibazaar.api.common.error.UnauthorizedException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * {@link GoogleIdTokenVerifier} using Nimbus (already on the classpath through Spring Security).
 * Google's JWK set is fetched on first use and cached by Nimbus according to its cache headers.
 */
@Slf4j
@Component
public class NimbusGoogleIdTokenVerifier implements GoogleIdTokenVerifier {

    private final AuthProperties.Google settings;
    private final NimbusJwtDecoder decoder;

    public NimbusGoogleIdTokenVerifier(AuthProperties authProperties) {
        this.settings = authProperties.google();
        this.decoder = NimbusJwtDecoder.withJwkSetUri(settings.jwkSetUri())
                .jwsAlgorithm(SignatureAlgorithm.RS256)
                .build();
        Set<String> issuers = Set.copyOf(settings.issuers());
        Set<String> audiences = Set.copyOf(settings.clientIds());
        OAuth2TokenValidator<Jwt> issuerValidator = jwt -> issuers.contains(jwt.getClaimAsString("iss"))
                ? OAuth2TokenValidatorResult.success()
                : failure("Unexpected issuer");
        OAuth2TokenValidator<Jwt> audienceValidator = jwt -> {
            List<String> audience = jwt.getAudience();
            return audience != null && audience.stream().anyMatch(audiences::contains)
                    ? OAuth2TokenValidatorResult.success()
                    : failure("Token was not issued for this application");
        };
        this.decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                new JwtTimestampValidator(), issuerValidator, audienceValidator));
    }

    @Override
    public GoogleIdentity verify(String idToken) {
        if (!settings.enabled()) {
            throw new ServiceUnavailableException("Google sign-in is not enabled.");
        }
        Jwt jwt;
        try {
            jwt = decoder.decode(idToken);
        } catch (BadJwtException ex) {
            log.info("Rejected Google ID token: {}", ex.getMessage());
            throw new UnauthorizedException(ErrorCode.INVALID_GOOGLE_TOKEN, "The Google ID token is invalid or expired.");
        } catch (JwtException ex) {
            log.error("Google ID token could not be verified", ex);
            throw new ServiceUnavailableException("Google sign-in is temporarily unavailable.");
        }
        String email = jwt.getClaimAsString("email");
        if (jwt.getSubject() == null || email == null) {
            throw new UnauthorizedException(ErrorCode.INVALID_GOOGLE_TOKEN, "The Google ID token has no email.");
        }
        return new GoogleIdentity(jwt.getSubject(), email, Boolean.TRUE.equals(jwt.getClaimAsBoolean("email_verified")),
                jwt.getClaimAsString("name"));
    }

    private static OAuth2TokenValidatorResult failure(String description) {
        return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", description, null));
    }
}
