package com.biharibazaar.api.auth.google;

/**
 * Verifies Google ID tokens server-side: signature against Google's published keys, issuer,
 * audience (our OAuth client ids) and expiry.
 */
public interface GoogleIdTokenVerifier {

    /**
     * @throws com.biharibazaar.api.common.error.UnauthorizedException       when the token is not valid
     * @throws com.biharibazaar.api.common.error.ServiceUnavailableException when Google sign-in is not configured
     *                                                                      or Google's keys cannot be fetched
     */
    GoogleIdentity verify(String idToken);
}
