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
    BATCH_ALREADY_EXISTS(HttpStatus.CONFLICT, "Batch already exists"),

    // Cart & wishlist
    PRODUCT_UNAVAILABLE(HttpStatus.UNPROCESSABLE_ENTITY, "Product unavailable"),
    MAX_QUANTITY_EXCEEDED(HttpStatus.UNPROCESSABLE_ENTITY, "Maximum quantity exceeded"),
    CART_LIMIT_REACHED(HttpStatus.UNPROCESSABLE_ENTITY, "Cart limit reached"),
    WISHLIST_LIMIT_REACHED(HttpStatus.UNPROCESSABLE_ENTITY, "Wishlist limit reached"),

    // Pricing, shipping & checkout
    COUPON_CODE_ALREADY_EXISTS(HttpStatus.CONFLICT, "Coupon code already in use"),
    COUPON_NOT_APPLICABLE(HttpStatus.UNPROCESSABLE_ENTITY, "Coupon not applicable"),
    SHIPPING_ZONE_CONFLICT(HttpStatus.CONFLICT, "Shipping zone conflict"),
    SHIPPING_UNAVAILABLE(HttpStatus.UNPROCESSABLE_ENTITY, "Shipping unavailable"),
    DUTY_RATE_ALREADY_EXISTS(HttpStatus.CONFLICT, "Duty rate already exists"),
    DUTIES_NOT_CONFIGURED(HttpStatus.SERVICE_UNAVAILABLE, "Import duties not configured"),
    CART_EMPTY(HttpStatus.UNPROCESSABLE_ENTITY, "Cart is empty"),
    CART_NOT_READY(HttpStatus.UNPROCESSABLE_ENTITY, "Cart needs attention"),
    MIN_ORDER_VALUE_NOT_MET(HttpStatus.UNPROCESSABLE_ENTITY, "Minimum order value not met"),
    ORDER_TOO_HEAVY(HttpStatus.UNPROCESSABLE_ENTITY, "Order too heavy"),
    CHECKOUT_TOTAL_CHANGED(HttpStatus.CONFLICT, "Order total changed"),
    TOO_MANY_PENDING_ORDERS(HttpStatus.CONFLICT, "Too many unpaid orders"),
    IDEMPOTENCY_KEY_REUSED(HttpStatus.UNPROCESSABLE_ENTITY, "Idempotency key reused"),

    // Payments
    ORDER_NOT_PAYABLE(HttpStatus.CONFLICT, "Order cannot be paid"),
    PAYMENT_IN_PROGRESS(HttpStatus.CONFLICT, "Payment in progress"),
    PAYMENT_NOT_APPROVED(HttpStatus.CONFLICT, "Payment not approved"),
    PAYMENT_DECLINED(HttpStatus.UNPROCESSABLE_ENTITY, "Payment declined"),
    PAYMENT_REJECTED(HttpStatus.BAD_GATEWAY, "Payment could not be started"),
    PAYMENT_GATEWAY_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Payment service unavailable"),
    PAYMENTS_NOT_CONFIGURED(HttpStatus.SERVICE_UNAVAILABLE, "Payments not configured"),
    WEBHOOK_REJECTED(HttpStatus.BAD_REQUEST, "Webhook rejected"),
    ORDER_NOT_REFUNDABLE(HttpStatus.CONFLICT, "Order cannot be refunded"),
    REFUND_LIMIT_EXCEEDED(HttpStatus.UNPROCESSABLE_ENTITY, "Refund limit exceeded"),
    REFUND_REJECTED(HttpStatus.UNPROCESSABLE_ENTITY, "Refund rejected"),

    // Order management & fulfilment
    INVALID_ORDER_TRANSITION(HttpStatus.CONFLICT, "Order status change not allowed"),
    ORDER_NOT_CANCELLABLE(HttpStatus.CONFLICT, "Order cannot be cancelled"),
    NO_OPEN_SHIPMENT(HttpStatus.CONFLICT, "No open shipment"),
    SHIPMENT_STATE_CONFLICT(HttpStatus.CONFLICT, "Shipment is not ready for this step"),
    STOCK_NOT_ALLOCATED(HttpStatus.CONFLICT, "Stock not allocated"),
    PICK_MISMATCH(HttpStatus.UNPROCESSABLE_ENTITY, "Scanned item does not match"),
    PICK_INCOMPLETE(HttpStatus.UNPROCESSABLE_ENTITY, "Picking not finished"),
    PRIOR_NOTICE_REQUIRED(HttpStatus.UNPROCESSABLE_ENTITY, "FDA Prior Notice required"),
    DOCUMENTS_REQUIRED(HttpStatus.UNPROCESSABLE_ENTITY, "Shipping documents required"),
    COMPANY_SETTINGS_INCOMPLETE(HttpStatus.UNPROCESSABLE_ENTITY, "Company settings incomplete"),
    ISSUE_NOT_ALLOWED(HttpStatus.CONFLICT, "Issue cannot be reported"),
    ISSUE_ALREADY_DECIDED(HttpStatus.CONFLICT, "Issue already decided"),

    // Phase 8: notifications, reviews and engagement
    INVALID_UNSUBSCRIBE_TOKEN(HttpStatus.BAD_REQUEST, "Invalid unsubscribe link"),
    NOTIFICATION_NOT_RETRYABLE(HttpStatus.CONFLICT, "Notification cannot be retried"),
    VARIANT_IN_STOCK(HttpStatus.CONFLICT, "Variant is in stock"),
    STOCK_ALERT_LIMIT_REACHED(HttpStatus.UNPROCESSABLE_ENTITY, "Too many stock alerts"),
    REVIEW_NOT_ALLOWED(HttpStatus.FORBIDDEN, "Review not allowed"),
    REVIEW_ALREADY_EXISTS(HttpStatus.CONFLICT, "Review already exists"),

    // Phase 9: admin reports, audit and settings
    EXCHANGE_RATE_MISSING(HttpStatus.UNPROCESSABLE_ENTITY, "Exchange rate missing"),
    INVALID_REPORT_RANGE(HttpStatus.BAD_REQUEST, "Invalid report range");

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
