package com.biharibazaar.api.security.ratelimit;

import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.ProblemDetailFactory;
import com.biharibazaar.api.common.error.ProblemResponseWriter;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.server.PathContainer;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Token-bucket rate limiting per client IP (Bucket4j), with buckets held in a bounded Caffeine cache.
 * Throttled requests get {@code 429} with {@code Retry-After} and a problem body; allowed requests get
 * {@code X-RateLimit-Remaining}.
 *
 * <p>Buckets live in this JVM, which is correct for the single-instance deployment. Running several
 * instances would need a shared Bucket4j backend.
 */
@Slf4j
@Component
@Order(RateLimitFilter.ORDER)
public class RateLimitFilter extends OncePerRequestFilter {

    public static final int ORDER = Ordered.HIGHEST_PRECEDENCE + 10;
    public static final String REMAINING_HEADER = "X-RateLimit-Remaining";

    private final boolean enabled;
    private final List<CompiledRule> rules;
    private final Cache<String, Bucket> buckets;
    private final ProblemDetailFactory problemFactory;
    private final ProblemResponseWriter responseWriter;

    public RateLimitFilter(RateLimitProperties properties,
                           ProblemDetailFactory problemFactory,
                           ProblemResponseWriter responseWriter) {
        this.enabled = properties.enabled();
        this.rules = properties.rules().stream().map(CompiledRule::compile).toList();
        this.buckets = Caffeine.newBuilder()
                .maximumSize(properties.maxTrackedClients())
                .expireAfterAccess(longestPeriod(properties).plusMinutes(1))
                .build();
        this.problemFactory = problemFactory;
        this.responseWriter = responseWriter;
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        return !enabled || "OPTIONS".equalsIgnoreCase(request.getMethod());
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        CompiledRule rule = findRule(request);
        if (rule == null) {
            filterChain.doFilter(request, response);
            return;
        }
        String clientKey = rule.name() + ':' + request.getRemoteAddr();
        Bucket bucket = buckets.get(clientKey, key -> rule.newBucket());
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        if (probe.isConsumed()) {
            response.setHeader(REMAINING_HEADER, Long.toString(probe.getRemainingTokens()));
            filterChain.doFilter(request, response);
            return;
        }
        Duration retryAfter = Duration.ofNanos(probe.getNanosToWaitForRefill());
        log.warn("Rate limit '{}' exceeded by {} on {} {}", rule.name(), request.getRemoteAddr(),
                request.getMethod(), request.getRequestURI());
        response.setHeader(REMAINING_HEADER, "0");
        responseWriter.write(response, problemFactory.create(ErrorCode.TOO_MANY_REQUESTS,
                "Too many requests. Retry after " + ProblemResponseWriter.retryAfterSeconds(retryAfter) + " seconds.",
                request.getRequestURI()), retryAfter);
    }

    private CompiledRule findRule(HttpServletRequest request) {
        PathContainer path = PathContainer.parsePath(request.getRequestURI());
        String method = request.getMethod().toUpperCase(Locale.ROOT);
        for (CompiledRule rule : rules) {
            if (rule.matches(method, path)) {
                return rule;
            }
        }
        return null;
    }

    private static Duration longestPeriod(RateLimitProperties properties) {
        return properties.rules().stream()
                .map(RateLimitProperties.Rule::period)
                .max(Duration::compareTo)
                .orElse(Duration.ofMinutes(1));
    }

    private record CompiledRule(String name, Set<String> methods, List<PathPattern> patterns,
                                long capacity, Duration period) {

        static CompiledRule compile(RateLimitProperties.Rule rule) {
            PathPatternParser parser = PathPatternParser.defaultInstance;
            return new CompiledRule(
                    rule.name(),
                    rule.methods().stream().map(m -> m.toUpperCase(Locale.ROOT)).collect(Collectors.toUnmodifiableSet()),
                    rule.patterns().stream().map(parser::parse).toList(),
                    rule.capacity(),
                    rule.period());
        }

        boolean matches(String method, PathContainer path) {
            return (methods.isEmpty() || methods.contains(method))
                    && patterns.stream().anyMatch(pattern -> pattern.matches(path));
        }

        Bucket newBucket() {
            return Bucket.builder()
                    .addLimit(limit -> limit.capacity(capacity).refillGreedy(capacity, period))
                    .build();
        }
    }
}
