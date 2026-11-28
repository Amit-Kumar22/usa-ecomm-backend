package com.biharibazaar.api.media.controller;

import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.ForbiddenException;
import com.biharibazaar.api.media.storage.LocalDiskMediaStorageService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.InputStream;

/**
 * Target of local pre-signed upload URLs (local storage only); stands in for the S3 endpoint.
 */
@Hidden
@RestController
@ConditionalOnProperty(prefix = "app.media", name = "storage", havingValue = "LOCAL")
@RequiredArgsConstructor
public class LocalMediaUploadController {

    private final LocalDiskMediaStorageService storage;

    @PutMapping(LocalDiskMediaStorageService.UPLOAD_PATH)
    public ResponseEntity<Void> upload(@RequestParam String key, @RequestParam String contentType,
                                       @RequestParam long contentLength, @RequestParam long expires,
                                       @RequestParam String signature, HttpServletRequest request) throws IOException {
        if (!storage.isValidSignature(key, contentType, contentLength, expires, signature)) {
            throw new ForbiddenException(ErrorCode.ACCESS_DENIED, "The upload URL is invalid or has expired.");
        }
        if (request.getContentLengthLong() != contentLength) {
            throw new ForbiddenException(ErrorCode.ACCESS_DENIED, "Content-Length does not match the signed upload.");
        }
        try (InputStream body = request.getInputStream()) {
            storage.put(key, contentType, body, contentLength);
        }
        return ResponseEntity.ok().build();
    }
}
