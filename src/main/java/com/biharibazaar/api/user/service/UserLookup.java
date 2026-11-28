package com.biharibazaar.api.user.service;

import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.ForbiddenException;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.error.UnauthorizedException;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.domain.UserStatus;
import com.biharibazaar.api.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Resolves users for other services with consistent errors.
 */
@Component
@RequiredArgsConstructor
public class UserLookup {

    private final UserRepository userRepository;

    /**
     * The authenticated caller's account. A deleted account behaves like an unauthenticated caller
     * (its access token may still be within its 15-minute lifetime); a blocked account gets 403.
     */
    public User requireActiveCaller(String publicId) {
        User user = userRepository.findByPublicId(publicId)
                .filter(found -> found.getStatus() != UserStatus.DELETED)
                .orElseThrow(() -> new UnauthorizedException(ErrorCode.AUTHENTICATION_REQUIRED,
                        "Full authentication is required to access this resource."));
        if (user.getStatus() == UserStatus.BLOCKED) {
            throw new ForbiddenException(ErrorCode.ACCOUNT_BLOCKED, "This account has been blocked.");
        }
        return user;
    }

    public User requireByPublicId(String publicId) {
        return userRepository.findByPublicId(publicId)
                .orElseThrow(() -> NotFoundException.of("User", publicId));
    }
}
