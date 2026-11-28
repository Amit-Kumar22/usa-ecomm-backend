package com.biharibazaar.api.common.error;

import com.biharibazaar.api.common.tracing.TraceContext;
import com.biharibazaar.api.config.AppProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Builds RFC 7807 problem documents with the extension members every error response must carry:
 * {@code errorCode}, {@code timestamp}, {@code traceId} and optionally {@code fieldErrors}.
 * Shared by the MVC exception handler and the security entry points so all errors look identical.
 */
@Component
@RequiredArgsConstructor
public class ProblemDetailFactory {

    public static final String ERROR_CODE = "errorCode";
    public static final String TIMESTAMP = "timestamp";
    public static final String TRACE_ID = "traceId";
    public static final String FIELD_ERRORS = "fieldErrors";

    private final AppProperties appProperties;
    private final Clock clock;

    public ProblemDetail create(ErrorCode errorCode, String detail, String instancePath) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(errorCode.getStatus(), detail);
        return enrich(problem, errorCode, instancePath);
    }

    public ProblemDetail createValidation(String detail, String instancePath, List<FieldErrorItem> fieldErrors) {
        return createWithFieldErrors(ErrorCode.VALIDATION_FAILED, detail, instancePath, fieldErrors);
    }

    public ProblemDetail createWithFieldErrors(ErrorCode errorCode, String detail, String instancePath,
                                               List<FieldErrorItem> fieldErrors) {
        ProblemDetail problem = create(errorCode, detail, instancePath);
        problem.setProperty(FIELD_ERRORS, fieldErrors);
        return problem;
    }

    /**
     * Adds the standard members to a problem produced elsewhere (e.g. by Spring MVC), keeping its
     * status and detail.
     */
    public ProblemDetail enrich(ProblemDetail problem, ErrorCode errorCode, String instancePath) {
        problem.setType(URI.create(appProperties.api().problemTypeBaseUri() + errorCode.slug()));
        problem.setTitle(errorCode.getTitle());
        if (instancePath != null) {
            problem.setInstance(URI.create(instancePath));
        }
        problem.setProperty(ERROR_CODE, errorCode.name());
        problem.setProperty(TIMESTAMP, Instant.now(clock));
        TraceContext.currentTraceId().ifPresent(traceId -> problem.setProperty(TRACE_ID, traceId));
        return problem;
    }
}
