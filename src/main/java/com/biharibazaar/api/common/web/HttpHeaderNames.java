package com.biharibazaar.api.common.web;

/**
 * Custom HTTP headers used by the API.
 */
public final class HttpHeaderNames {

    public static final String REQUEST_ID = "X-Request-Id";
    public static final String IDEMPOTENCY_KEY = "Idempotency-Key";

    private HttpHeaderNames() {
    }
}
