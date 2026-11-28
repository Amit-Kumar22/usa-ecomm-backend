package com.biharibazaar.api.common.error;

/**
 * A feature or downstream dependency is not available (not configured, provider outage). Maps to 503.
 */
public class ServiceUnavailableException extends ApiException {

    public ServiceUnavailableException(String message) {
        super(ErrorCode.SERVICE_UNAVAILABLE, message);
    }
}
