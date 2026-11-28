package com.biharibazaar.api.common.tracing;

import org.slf4j.MDC;

import java.util.Optional;

/**
 * Access to the per-request trace id stored in the logging MDC by {@link RequestTraceFilter}.
 */
public final class TraceContext {

    public static final String MDC_TRACE_ID = "traceId";

    private TraceContext() {
    }

    public static Optional<String> currentTraceId() {
        return Optional.ofNullable(MDC.get(MDC_TRACE_ID));
    }

    static void put(String traceId) {
        MDC.put(MDC_TRACE_ID, traceId);
    }

    static void clear() {
        MDC.remove(MDC_TRACE_ID);
    }
}
