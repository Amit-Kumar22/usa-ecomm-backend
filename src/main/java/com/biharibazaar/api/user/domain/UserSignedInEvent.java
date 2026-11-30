package com.biharibazaar.api.user.domain;

/**
 * Published inside the sign-in transaction when the client sent a guest cart token.
 */
public record UserSignedInEvent(String userPublicId, String guestCartToken) {

    @Override
    public String toString() {
        return "UserSignedInEvent[userPublicId=" + userPublicId + "]";
    }
}
