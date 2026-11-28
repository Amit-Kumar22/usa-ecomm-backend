package com.biharibazaar.api.media.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Media storage settings under {@code app.media}.
 *
 * @param storage            LOCAL (disk, local profile) or S3 (AWS S3, Cloudflare R2, DigitalOcean Spaces, MinIO)
 * @param publicBaseUrl      base URL objects are served from (CDN or bucket URL); public URLs are
 *                           {@code publicBaseUrl + "/" + key}
 * @param maxUploadBytes     largest accepted image
 * @param presignedUploadTtl lifetime of a pre-signed upload URL
 */
@Validated
@ConfigurationProperties(prefix = "app.media")
public record MediaProperties(
        @NotNull Storage storage,
        @NotBlank String publicBaseUrl,
        @Min(1024) long maxUploadBytes,
        @NotNull Duration presignedUploadTtl,
        @Valid Local local,
        @Valid S3 s3
) {

    public enum Storage {
        LOCAL,
        S3
    }

    /**
     * @param rootDir       directory files are written to
     * @param uploadBaseUrl base URL of this API, used to build signed local upload URLs
     */
    public record Local(String rootDir, String uploadBaseUrl) {
    }

    /**
     * @param endpoint        custom endpoint for R2/Spaces/MinIO; blank for AWS S3
     * @param region          AWS region, or {@code auto} for Cloudflare R2
     * @param pathStyleAccess required by MinIO and some S3-compatible providers
     */
    public record S3(String bucket, String region, String endpoint, String accessKey, String secretKey,
                     boolean pathStyleAccess) {
    }
}
