package com.biharibazaar.api.media.storage;

import java.time.Instant;
import java.util.Map;

/**
 * Instructions for a direct upload: send {@code method} to {@code url} with exactly these headers.
 */
public record PresignedUpload(String url, String method, Map<String, String> headers, Instant expiresAt) {
}
