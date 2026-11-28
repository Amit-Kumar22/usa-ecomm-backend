package com.biharibazaar.api.media.storage;

import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.io.InputStream;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;

/**
 * S3-compatible storage (AWS S3, Cloudflare R2, DigitalOcean Spaces, MinIO), selected by endpoint and
 * region configuration. Objects are immutable (new key per upload), so they are cached for a year.
 */
public class S3MediaStorageService implements MediaStorageService {

    static final String CACHE_CONTROL = "public, max-age=31536000, immutable";

    private final S3Client s3Client;
    private final S3Presigner presigner;
    private final String bucket;

    public S3MediaStorageService(S3Client s3Client, S3Presigner presigner, String bucket) {
        this.s3Client = s3Client;
        this.presigner = presigner;
        this.bucket = bucket;
    }

    @Override
    public void put(String key, String contentType, InputStream data, long contentLength) {
        try {
            s3Client.putObject(PutObjectRequest.builder()
                            .bucket(bucket)
                            .key(key)
                            .contentType(contentType)
                            .contentLength(contentLength)
                            .cacheControl(CACHE_CONTROL)
                            .build(),
                    RequestBody.fromInputStream(data, contentLength));
        } catch (RuntimeException ex) {
            throw new MediaStorageException("Could not upload media to object storage", ex);
        }
    }

    @Override
    public PresignedUpload presignPut(String key, String contentType, long contentLength, Duration ttl) {
        try {
            PresignedPutObjectRequest presigned = presigner.presignPutObject(PutObjectPresignRequest.builder()
                    .signatureDuration(ttl)
                    .putObjectRequest(PutObjectRequest.builder()
                            .bucket(bucket)
                            .key(key)
                            .contentType(contentType)
                            .contentLength(contentLength)
                            .cacheControl(CACHE_CONTROL)
                            .build())
                    .build());
            return new PresignedUpload(presigned.url().toString(), "PUT",
                    Map.of("Content-Type", contentType, "Cache-Control", CACHE_CONTROL), presigned.expiration());
        } catch (RuntimeException ex) {
            throw new MediaStorageException("Could not create a pre-signed upload URL", ex);
        }
    }

    @Override
    public Optional<StoredObject> stat(String key) {
        try {
            HeadObjectResponse head = s3Client.headObject(HeadObjectRequest.builder().bucket(bucket).key(key).build());
            return Optional.of(new StoredObject(key, head.contentLength(), head.contentType()));
        } catch (NoSuchKeyException ex) {
            return Optional.empty();
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404) {
                return Optional.empty();
            }
            throw new MediaStorageException("Could not read object metadata", ex);
        } catch (RuntimeException ex) {
            throw new MediaStorageException("Could not read object metadata", ex);
        }
    }

    @Override
    public byte[] readHead(String key, int maxBytes) {
        try {
            ResponseBytes<GetObjectResponse> bytes = s3Client.getObjectAsBytes(GetObjectRequest.builder()
                    .bucket(bucket).key(key).range("bytes=0-" + (maxBytes - 1)).build());
            return bytes.asByteArray();
        } catch (RuntimeException ex) {
            throw new MediaStorageException("Could not read object", ex);
        }
    }

    @Override
    public void delete(String key) {
        try {
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build());
        } catch (RuntimeException ex) {
            throw new MediaStorageException("Could not delete object", ex);
        }
    }
}
