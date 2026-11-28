package com.biharibazaar.api.common.error;

import java.time.Duration;

/**
 * The caller must wait before retrying (cool-downs, locks). Carries the wait time, which becomes the
 * {@code Retry-After} header.
 */
public class TooManyRequestsException extends ApiException {

    public TooManyRequestsException(String message, Duration retryAfter) {
        super(ErrorCode.TOO_MANY_REQUESTS, message, retryAfter);
    }

    public TooManyRequestsException(ErrorCode errorCode, String message, Duration retryAfter) {
        super(errorCode, message, retryAfter);
    }
}
