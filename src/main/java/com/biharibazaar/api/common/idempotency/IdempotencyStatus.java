package com.biharibazaar.api.common.idempotency;

/**
 * Lifecycle of a stored idempotency key.
 */
public enum IdempotencyStatus {
    /** The first request with this key is still being processed; retries must wait or get 409. */
    IN_PROGRESS,
    /** Processing finished; retries replay the stored response. */
    COMPLETED,
    /** Processing failed before producing a durable result; the key may be retried. */
    FAILED
}
