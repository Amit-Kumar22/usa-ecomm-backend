package com.biharibazaar.api.common.error;

import lombok.Getter;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

import java.util.Arrays;
import java.util.Locale;

/**
 * Machine-readable error codes returned in the {@code errorCode} field of every problem response.
 * Clients (web, Android) switch on these values, so existing names must never change meaning.
 * Feature modules add their own codes here as they are built.
 */
@Getter
public enum ErrorCode {

    MALFORMED_REQUEST(HttpStatus.BAD_REQUEST, "Malformed request"),
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "Validation failed"),
    AUTHENTICATION_REQUIRED(HttpStatus.UNAUTHORIZED, "Authentication required"),
    ACCESS_DENIED(HttpStatus.FORBIDDEN, "Access denied"),
    RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND, "Resource not found"),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "Method not allowed"),
    NOT_ACCEPTABLE(HttpStatus.NOT_ACCEPTABLE, "Not acceptable"),
    CONFLICT(HttpStatus.CONFLICT, "Conflict"),
    CONCURRENT_MODIFICATION(HttpStatus.CONFLICT, "Concurrent modification"),
    DATA_INTEGRITY_VIOLATION(HttpStatus.CONFLICT, "Data integrity violation"),
    PAYLOAD_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "Payload too large"),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Unsupported media type"),
    BUSINESS_RULE_VIOLATION(HttpStatus.UNPROCESSABLE_ENTITY, "Business rule violation"),
    TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS, "Too many requests"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error"),
    SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Service unavailable"),

    // Authentication & accounts
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Invalid credentials"),
    INVALID_TOKEN(HttpStatus.UNAUTHORIZED, "Invalid or expired token"),
    REFRESH_TOKEN_REUSED(HttpStatus.UNAUTHORIZED, "Refresh token reuse detected"),
    INVALID_GOOGLE_TOKEN(HttpStatus.UNAUTHORIZED, "Invalid Google ID token"),
    ACCOUNT_BLOCKED(HttpStatus.FORBIDDEN, "Account blocked"),
    EMAIL_NOT_VERIFIED(HttpStatus.FORBIDDEN, "Email not verified"),
    ACCOUNT_LOCKED(HttpStatus.LOCKED, "Account temporarily locked"),
    EMAIL_ALREADY_REGISTERED(HttpStatus.CONFLICT, "Email already registered"),
    EMAIL_ALREADY_VERIFIED(HttpStatus.CONFLICT, "Email already verified"),
    INVALID_OTP(HttpStatus.UNPROCESSABLE_ENTITY, "Invalid verification code"),
    OTP_EXPIRED(HttpStatus.UNPROCESSABLE_ENTITY, "Verification code expired"),
    OTP_ATTEMPTS_EXCEEDED(HttpStatus.UNPROCESSABLE_ENTITY, "Too many verification attempts"),
    INVALID_RESET_TOKEN(HttpStatus.UNPROCESSABLE_ENTITY, "Invalid or expired password reset token"),
    CURRENT_PASSWORD_INCORRECT(HttpStatus.UNPROCESSABLE_ENTITY, "Current password incorrect"),

    // Addresses
    ADDRESS_LIMIT_REACHED(HttpStatus.UNPROCESSABLE_ENTITY, "Address limit reached"),

    // Catalog & media
    SLUG_ALREADY_EXISTS(HttpStatus.CONFLICT, "Slug already in use"),
    SKU_ALREADY_EXISTS(HttpStatus.CONFLICT, "SKU already in use"),
    CATEGORY_NOT_EMPTY(HttpStatus.CONFLICT, "Category not empty"),
    PRODUCT_NOT_PUBLISHABLE(HttpStatus.UNPROCESSABLE_ENTITY, "Product not publishable"),
    MEDIA_NOT_READY(HttpStatus.UNPROCESSABLE_ENTITY, "Media upload not completed"),
    MEDIA_STORAGE_FAILED(HttpStatus.BAD_GATEWAY, "Media storage failed"),

    // Inventory & procurement
    INSUFFICIENT_STOCK(HttpStatus.CONFLICT, "Insufficient stock"),
    BATCH_ALREADY_EXISTS(HttpStatus.CONFLICT, "Batch already exists");

    private final HttpStatus status;
    private final String title;

    ErrorCode(HttpStatus status, String title) {
        this.status = status;
        this.title = title;
    }

    /**
     * Slug used to build the problem {@code type} URI, e.g. {@code resource-not-found}.
     */
    public String slug() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /**
     * Best generic code for a status produced by the framework itself (404 for unknown routes,
     * 405, 415 and so on).
     */
    public static ErrorCode fromStatus(HttpStatusCode statusCode) {
        return Arrays.stream(values())
                .filter(code -> code.status.value() == statusCode.value())
                .findFirst()
                .orElse(statusCode.is4xxClientError() ? MALFORMED_REQUEST : INTERNAL_ERROR);
    }
}
