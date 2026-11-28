package com.biharibazaar.api.common.error;

/**
 * The request conflicts with the current state of a resource (duplicate SKU, email already
 * registered). Maps to 409.
 */
public class ConflictException extends ApiException {

    public ConflictException(String message) {
        super(ErrorCode.CONFLICT, message);
    }

    public ConflictException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
