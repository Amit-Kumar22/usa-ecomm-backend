package com.biharibazaar.api.common.tracing;

import com.biharibazaar.api.common.web.HttpHeaderNames;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Assigns every request a trace id, taken from an incoming {@code X-Request-Id} header when it is
 * well formed (so Nginx or a client can correlate) or generated otherwise. The id is placed in the
 * MDC for logging, echoed in the response header and included in every problem response.
 *
 * <p>Runs before Spring Security so that authentication failures are traceable too. Logs one
 * summary line per request; query strings are not logged because they may carry tokens.
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestTraceFilter extends OncePerRequestFilter {

    private static final Pattern VALID_REQUEST_ID = Pattern.compile("^[A-Za-z0-9._-]{8,64}$");
    private static final String HEALTH_PATH_PREFIX = "/actuator/health";

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        String traceId = resolveTraceId(request.getHeader(HttpHeaderNames.REQUEST_ID));
        long startNanos = System.nanoTime();
        TraceContext.put(traceId);
        response.setHeader(HttpHeaderNames.REQUEST_ID, traceId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            if (!request.getRequestURI().startsWith(HEALTH_PATH_PREFIX)) {
                long durationMs = (System.nanoTime() - startNanos) / 1_000_000;
                log.info("{} {} -> {} ({} ms)", request.getMethod(), request.getRequestURI(),
                        response.getStatus(), durationMs);
            }
            TraceContext.clear();
        }
    }

    static String resolveTraceId(String incoming) {
        if (incoming != null && VALID_REQUEST_ID.matcher(incoming).matches()) {
            return incoming;
        }
        return UUID.randomUUID().toString();
    }
}
