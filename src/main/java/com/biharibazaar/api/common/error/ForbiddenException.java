package com.biharibazaar.api.common.error;

/**
 * The caller is authenticated but not allowed to act on this specific resource (ownership checks
 * that role-based {@code @PreAuthorize} cannot express). Maps to 403.
 */
public class ForbiddenException extends ApiException {

    public ForbiddenException(String message) {
        super(ErrorCode.ACCESS_DENIED, message);
    }

    public ForbiddenException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
