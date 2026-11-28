package com.biharibazaar.api.common.error;

import lombok.Getter;

import java.time.Duration;
import java.util.Optional;

/**
 * Base class for expected, client-facing failures. The message becomes the problem {@code detail}
 * and is shown to API consumers, so it must never contain secrets or internal identifiers.
 */
public abstract class ApiException extends RuntimeException {

    @Getter
    private final ErrorCode errorCode;
    private final Duration retryAfter;

    protected ApiException(ErrorCode errorCode, String message) {
        this(errorCode, message, (Duration) null);
    }

    protected ApiException(ErrorCode errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.retryAfter = null;
    }

    /**
     * @param retryAfter when set, sent to the client as a {@code Retry-After} header (seconds)
     */
    protected ApiException(ErrorCode errorCode, String message, Duration retryAfter) {
        super(message);
        this.errorCode = errorCode;
        this.retryAfter = retryAfter;
    }

    public Optional<Duration> retryAfter() {
        return Optional.ofNullable(retryAfter);
    }
}
