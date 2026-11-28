package com.biharibazaar.api.common.error;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Duration;

/**
 * Writes a problem document straight to the servlet response, for code that runs outside Spring MVC
 * (security entry points, servlet filters).
 */
@Component
@RequiredArgsConstructor
public class ProblemResponseWriter {

    private final ObjectMapper objectMapper;

    public void write(HttpServletResponse response, ProblemDetail problem) throws IOException {
        write(response, problem, null);
    }

    public void write(HttpServletResponse response, ProblemDetail problem, Duration retryAfter) throws IOException {
        response.setStatus(problem.getStatus());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        if (retryAfter != null) {
            response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(retryAfterSeconds(retryAfter)));
        }
        objectMapper.writeValue(response.getOutputStream(), problem);
    }

    /**
     * Whole seconds, rounded up and at least 1, as required by the {@code Retry-After} header.
     */
    public static long retryAfterSeconds(Duration retryAfter) {
        long seconds = retryAfter.toSeconds() + (retryAfter.toNanosPart() > 0 ? 1 : 0);
        return Math.max(1, seconds);
    }
}
