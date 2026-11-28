package com.biharibazaar.api.common.error;

/**
 * The requested resource does not exist (or is not visible to the caller). Maps to 404.
 */
public class NotFoundException extends ApiException {

    public NotFoundException(String message) {
        super(ErrorCode.RESOURCE_NOT_FOUND, message);
    }

    public static NotFoundException of(String resourceName, Object publicId) {
        return new NotFoundException(resourceName + " '" + publicId + "' was not found");
    }
}
