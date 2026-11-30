package com.biharibazaar.api.security;

import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.UnauthorizedException;
import org.springframework.security.authentication.AuthenticationTrustResolverImpl;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

/**
 * Access to the authenticated caller. The principal name is the user's public id (JWT {@code sub}).
 */
public final class CurrentUser {

    private static final AuthenticationTrustResolverImpl TRUST_RESOLVER = new AuthenticationTrustResolverImpl();

    private CurrentUser() {
    }

    public static String publicId() {
        return authentication().getName();
    }

    /**
     * The caller's public id, or empty for an anonymous request.
     */
    public static Optional<String> optionalPublicId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null || !authentication.isAuthenticated() || TRUST_RESOLVER.isAnonymous(authentication)
                ? Optional.empty() : Optional.of(authentication.getName());
    }

    public static Set<Role> roles() {
        Set<Role> roles = EnumSet.noneOf(Role.class);
        for (GrantedAuthority authority : authentication().getAuthorities()) {
            String name = authority.getAuthority();
            if (name != null && name.startsWith("ROLE_")) {
                try {
                    roles.add(Role.valueOf(name.substring("ROLE_".length())));
                } catch (IllegalArgumentException ignored) {
                    // Authorities outside the platform role set carry no meaning here.
                }
            }
        }
        return roles;
    }

    public static boolean hasRole(Role role) {
        return roles().contains(role);
    }

    private static Authentication authentication() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated() || TRUST_RESOLVER.isAnonymous(authentication)) {
            throw new UnauthorizedException(ErrorCode.AUTHENTICATION_REQUIRED,
                    "Full authentication is required to access this resource.");
        }
        return authentication;
    }
}
