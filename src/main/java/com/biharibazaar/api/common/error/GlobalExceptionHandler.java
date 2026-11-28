package com.biharibazaar.api.common.error;

import jakarta.persistence.OptimisticLockException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.metadata.ConstraintDescriptor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.mapping.PropertyReferenceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationTrustResolver;
import org.springframework.security.authentication.AuthenticationTrustResolverImpl;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The single translation point from exceptions to RFC 7807 problem responses.
 *
 * <p>Framework exceptions (unknown route, bad JSON, wrong method, unsupported media type, ...) are
 * handled by {@link ResponseEntityExceptionHandler} and enriched in
 * {@link #handleExceptionInternal}. Application and persistence exceptions have dedicated handlers.
 * Internal details (SQL, stack traces, exception messages of unexpected errors) never reach the
 * client; they are logged together with the trace id the client receives.
 */
@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final AuthenticationTrustResolver TRUST_RESOLVER = new AuthenticationTrustResolverImpl();

    private final ProblemDetailFactory problemFactory;

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ProblemDetail> handleApiException(ApiException ex, HttpServletRequest request) {
        if (ex.getErrorCode().getStatus().is5xxServerError()) {
            log.error("Request failed: {}", ex.getMessage(), ex);
        } else {
            log.debug("Request rejected [{}]: {}", ex.getErrorCode(), ex.getMessage());
        }
        ProblemDetail problem = ex instanceof ValidationException validation
                ? problemFactory.createWithFieldErrors(validation.getErrorCode(), ex.getMessage(), request.getRequestURI(),
                validation.getFieldErrors())
                : problemFactory.create(ex.getErrorCode(), ex.getMessage(), request.getRequestURI());
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(problem.getStatus())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON);
        ex.retryAfter().ifPresent(retryAfter -> builder.header(HttpHeaders.RETRY_AFTER,
                Long.toString(ProblemResponseWriter.retryAfterSeconds(retryAfter))));
        return builder.body(problem);
    }

    @ExceptionHandler(PropertyReferenceException.class)
    public ResponseEntity<ProblemDetail> handleUnknownSortProperty(PropertyReferenceException ex,
                                                                   HttpServletRequest request) {
        return respond(problemFactory.createValidation("Unsupported sort property.", request.getRequestURI(),
                List.of(new FieldErrorItem("sort", "Unknown property '" + ex.getPropertyName() + "'", "Sort"))));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ProblemDetail> handleConstraintViolation(ConstraintViolationException ex,
                                                                   HttpServletRequest request) {
        List<FieldErrorItem> fieldErrors = ex.getConstraintViolations().stream()
                .map(GlobalExceptionHandler::toFieldError)
                .sorted(Comparator.comparing(FieldErrorItem::field))
                .toList();
        return respond(problemFactory.createValidation(
                "One or more fields are invalid.", request.getRequestURI(), fieldErrors));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || TRUST_RESOLVER.isAnonymous(authentication)) {
            return respond(problemFactory.create(ErrorCode.AUTHENTICATION_REQUIRED,
                    "Full authentication is required to access this resource.", request.getRequestURI()));
        }
        return respond(problemFactory.create(ErrorCode.ACCESS_DENIED,
                "You do not have permission to perform this action.", request.getRequestURI()));
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ProblemDetail> handleAuthentication(AuthenticationException ex, HttpServletRequest request) {
        return respond(problemFactory.create(ErrorCode.AUTHENTICATION_REQUIRED,
                "Full authentication is required to access this resource.", request.getRequestURI()));
    }

    @ExceptionHandler({OptimisticLockingFailureException.class, OptimisticLockException.class})
    public ResponseEntity<ProblemDetail> handleOptimisticLock(RuntimeException ex, HttpServletRequest request) {
        log.info("Optimistic lock conflict on {}: {}", request.getRequestURI(), ex.getMessage());
        return respond(problemFactory.create(ErrorCode.CONCURRENT_MODIFICATION,
                "The resource was modified by another request. Reload it and try again.",
                request.getRequestURI()));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ProblemDetail> handleDataIntegrity(DataIntegrityViolationException ex,
                                                             HttpServletRequest request) {
        log.warn("Data integrity violation on {}: {}", request.getRequestURI(),
                ex.getMostSpecificCause().getMessage());
        return respond(problemFactory.create(ErrorCode.DATA_INTEGRITY_VIOLATION,
                "The request conflicts with existing data.", request.getRequestURI()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Unhandled exception on {} {}", request.getMethod(), request.getRequestURI(), ex);
        return respond(problemFactory.create(ErrorCode.INTERNAL_ERROR,
                "An unexpected error occurred. Quote the traceId when contacting support.",
                request.getRequestURI()));
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(@NonNull MethodArgumentNotValidException ex,
                                                                  @NonNull HttpHeaders headers,
                                                                  @NonNull HttpStatusCode status,
                                                                  @NonNull WebRequest request) {
        List<FieldErrorItem> fieldErrors = new ArrayList<>();
        ex.getBindingResult().getFieldErrors().forEach(error -> fieldErrors.add(toFieldError(error)));
        ex.getBindingResult().getGlobalErrors().forEach(error ->
                fieldErrors.add(new FieldErrorItem(error.getObjectName(), error.getDefaultMessage(), error.getCode())));
        ProblemDetail problem = problemFactory.createValidation(
                "One or more fields are invalid.", path(request), fieldErrors);
        return ResponseEntity.status(problem.getStatus()).headers(headers)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON).body(problem);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(@NonNull HandlerMethodValidationException ex,
                                                                            @NonNull HttpHeaders headers,
                                                                            @NonNull HttpStatusCode status,
                                                                            @NonNull WebRequest request) {
        List<FieldErrorItem> fieldErrors = new ArrayList<>();
        ex.getParameterValidationResults().forEach(result -> {
            String parameterName = result.getMethodParameter().getParameterName();
            for (MessageSourceResolvable error : result.getResolvableErrors()) {
                String field = error instanceof FieldError fieldError ? fieldError.getField() : parameterName;
                fieldErrors.add(new FieldErrorItem(field, error.getDefaultMessage(), lastCode(error)));
            }
        });
        ProblemDetail problem = problemFactory.createValidation(
                "One or more parameters are invalid.", path(request), fieldErrors);
        return ResponseEntity.status(problem.getStatus()).headers(headers)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON).body(problem);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(@NonNull Exception ex,
                                                             @Nullable Object body,
                                                             @NonNull HttpHeaders headers,
                                                             @NonNull HttpStatusCode statusCode,
                                                             @NonNull WebRequest request) {
        ProblemDetail problem = body instanceof ProblemDetail existing
                ? existing
                : ProblemDetail.forStatusAndDetail(statusCode, ex.getMessage());
        problemFactory.enrich(problem, ErrorCode.fromStatus(statusCode), path(request));
        if (statusCode.is5xxServerError()) {
            log.error("Framework error on {}", path(request), ex);
        }
        return ResponseEntity.status(statusCode).headers(headers)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON).body(problem);
    }

    private static ResponseEntity<ProblemDetail> respond(ProblemDetail problem) {
        return ResponseEntity.status(problem.getStatus())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem);
    }

    private static FieldErrorItem toFieldError(FieldError error) {
        return new FieldErrorItem(error.getField(), error.getDefaultMessage(), error.getCode());
    }

    private static FieldErrorItem toFieldError(ConstraintViolation<?> violation) {
        ConstraintDescriptor<?> descriptor = violation.getConstraintDescriptor();
        String code = descriptor == null ? null : descriptor.getAnnotation().annotationType().getSimpleName();
        return new FieldErrorItem(leafPath(violation.getPropertyPath().toString()), violation.getMessage(), code);
    }

    /**
     * Strips the method name from method-validation paths ({@code search.size} becomes {@code size}).
     */
    private static String leafPath(String propertyPath) {
        int firstDot = propertyPath.indexOf('.');
        return firstDot < 0 ? propertyPath : propertyPath.substring(firstDot + 1);
    }

    private static String lastCode(MessageSourceResolvable error) {
        String[] codes = error.getCodes();
        if (codes == null || codes.length == 0) {
            return null;
        }
        return codes[codes.length - 1];
    }

    private static String path(WebRequest request) {
        if (request instanceof ServletWebRequest servletRequest) {
            return servletRequest.getRequest().getRequestURI();
        }
        return null;
    }
}
