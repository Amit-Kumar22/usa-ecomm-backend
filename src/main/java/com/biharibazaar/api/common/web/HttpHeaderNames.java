package com.biharibazaar.api.common.web;

/**
 * Custom HTTP headers used by the API.
 */
public final class HttpHeaderNames {

    public static final String REQUEST_ID = "X-Request-Id";
    public static final String IDEMPOTENCY_KEY = "Idempotency-Key";

    /** Set to {@code true} when an earlier result was returned for a repeated {@link #IDEMPOTENCY_KEY}. */
    public static final String IDEMPOTENT_REPLAYED = "Idempotent-Replayed";
    /** A guest's cart token. */
    public static final String CART_TOKEN = "X-Cart-Token";

    private HttpHeaderNames() {
    }
}
