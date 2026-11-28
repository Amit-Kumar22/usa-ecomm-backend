package com.biharibazaar.api.common.error;

/**
 * Authentication failed or the presented credential (password, refresh token, ID token) is not
 * acceptable. Maps to 401 unless the given code says otherwise.
 */
public class UnauthorizedException extends ApiException {

    public UnauthorizedException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
