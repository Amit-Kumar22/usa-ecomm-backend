package com.biharibazaar.api.common.error;

/**
 * A syntactically valid request that violates a domain rule (insufficient stock, order not
 * cancellable in its current status). Maps to 422 unless a more specific {@link ErrorCode} is given.
 */
public class BusinessRuleException extends ApiException {

    public BusinessRuleException(String message) {
        super(ErrorCode.BUSINESS_RULE_VIOLATION, message);
    }

    public BusinessRuleException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
