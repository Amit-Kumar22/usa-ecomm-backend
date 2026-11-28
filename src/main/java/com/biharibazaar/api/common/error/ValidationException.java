package com.biharibazaar.api.common.error;

import lombok.Getter;

import java.util.List;

/**
 * Semantic validation that Bean Validation cannot express (unknown state code, PO box address,
 * unsupported sort property). Rendered exactly like annotation-based validation: 400 with
 * {@code fieldErrors}.
 */
@Getter
public class ValidationException extends ApiException {

    private final List<FieldErrorItem> fieldErrors;

    public ValidationException(String message, List<FieldErrorItem> fieldErrors) {
        this(ErrorCode.VALIDATION_FAILED, message, fieldErrors);
    }

    /**
     * For rule sets with their own code and status, e.g. {@code PRODUCT_NOT_PUBLISHABLE} (422).
     */
    public ValidationException(ErrorCode errorCode, String message, List<FieldErrorItem> fieldErrors) {
        super(errorCode, message);
        this.fieldErrors = List.copyOf(fieldErrors);
    }

    public static ValidationException ofField(String field, String message, String code) {
        return new ValidationException("One or more fields are invalid.",
                List.of(new FieldErrorItem(field, message, code)));
    }
}
