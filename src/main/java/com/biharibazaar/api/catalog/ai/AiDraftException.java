package com.biharibazaar.api.catalog.ai;

/**
 * The AI service could not produce a draft. {@code reason} decides what the admin is told.
 */
public class AiDraftException extends RuntimeException {

    public enum Reason {
        /** Quota or rate limit at the provider. */
        BUSY,
        /** Key rejected, model unknown, or the request was refused as malformed. */
        MISCONFIGURED,
        /** The provider's safety filters blocked the photos or text. */
        BLOCKED,
        /** Timeout, outage or an answer that was not usable JSON. */
        UNAVAILABLE
    }

    private final Reason reason;

    public AiDraftException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public AiDraftException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
