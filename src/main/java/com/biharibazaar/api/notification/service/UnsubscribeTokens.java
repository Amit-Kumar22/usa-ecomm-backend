package com.biharibazaar.api.notification.service;

import com.biharibazaar.api.security.TokenHasher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Signed tokens for the unsubscribe link in marketing emails. They do not expire, because a link in an
 * old email must keep working, and they can do nothing except switch marketing email off.
 */
@Component
@RequiredArgsConstructor
public class UnsubscribeTokens {

    private static final String PURPOSE = "unsubscribe:marketing-email:";
    private static final Pattern FORMAT = Pattern.compile("[0-9a-f-]{36}\\.[0-9a-f]{64}");

    private final TokenHasher hasher;

    public String issue(String userPublicId) {
        return userPublicId + "." + hasher.hash(PURPOSE + userPublicId);
    }

    /**
     * @return the user's public id when the token is genuine
     */
    public Optional<String> verify(String token) {
        if (token == null || !FORMAT.matcher(token).matches()) {
            return Optional.empty();
        }
        String userPublicId = token.substring(0, 36);
        return hasher.matches(PURPOSE + userPublicId, token.substring(37)) ? Optional.of(userPublicId) : Optional.empty();
    }
}
