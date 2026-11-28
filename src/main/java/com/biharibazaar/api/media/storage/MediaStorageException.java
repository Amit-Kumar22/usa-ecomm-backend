package com.biharibazaar.api.media.storage;

import com.biharibazaar.api.common.error.ApiException;
import com.biharibazaar.api.common.error.ErrorCode;

/**
 * The storage backend failed (network, credentials, provider outage). Maps to 502.
 */
public class MediaStorageException extends ApiException {

    public MediaStorageException(String message, Throwable cause) {
        super(ErrorCode.MEDIA_STORAGE_FAILED, message, cause);
    }
}
