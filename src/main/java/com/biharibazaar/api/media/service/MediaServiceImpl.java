package com.biharibazaar.api.media.service;

import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.media.config.MediaProperties;
import com.biharibazaar.api.media.domain.MediaAsset;
import com.biharibazaar.api.media.domain.MediaContentType;
import com.biharibazaar.api.media.dto.MediaAssetResponse;
import com.biharibazaar.api.media.dto.PresignedUploadRequest;
import com.biharibazaar.api.media.dto.PresignedUploadResponse;
import com.biharibazaar.api.media.repository.MediaAssetRepository;
import com.biharibazaar.api.media.storage.MediaStorageService;
import com.biharibazaar.api.media.storage.PresignedUpload;
import com.biharibazaar.api.media.storage.StoredObject;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class MediaServiceImpl implements MediaService {

    private final MediaStorageService storage;
    private final MediaAssetRepository repository;
    private final MediaUrlResolver urlResolver;
    private final MediaProperties properties;
    private final Clock clock;

    @Override
    @Transactional
    public MediaAssetResponse upload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ValidationException.ofField("file", "must not be empty", "NotEmpty");
        }
        requireSize(file.getSize(), "file");
        try (InputStream in = new BufferedInputStream(file.getInputStream())) {
            in.mark(MediaContentType.SIGNATURE_BYTES);
            byte[] head = in.readNBytes(MediaContentType.SIGNATURE_BYTES);
            in.reset();
            MediaContentType type = MediaContentType.detect(head).orElseThrow(MediaServiceImpl::unsupportedType);
            String key = newKey(type);
            storage.put(key, type.mimeType(), in, file.getSize());
            MediaAsset asset = repository.save(MediaAsset.uploaded(key, type, file.getSize(),
                    sanitizeFilename(file.getOriginalFilename())));
            log.info("Stored media asset {} ({} bytes, {})", asset.getPublicId(), file.getSize(), type.mimeType());
            return toResponse(asset);
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not read uploaded file", ex);
        }
    }

    @Override
    @Transactional
    public PresignedUploadResponse createPresignedUpload(PresignedUploadRequest request) {
        MediaContentType type = MediaContentType.fromMimeType(request.contentType())
                .orElseThrow(MediaServiceImpl::unsupportedType);
        requireSize(request.sizeBytes(), "sizeBytes");
        String key = newKey(type);
        MediaAsset asset = repository.save(MediaAsset.pending(key, type, request.sizeBytes(),
                sanitizeFilename(request.filename())));
        PresignedUpload upload = storage.presignPut(key, type.mimeType(), request.sizeBytes(),
                properties.presignedUploadTtl());
        return new PresignedUploadResponse(asset.getPublicId(), upload.url(), upload.method(), upload.headers(),
                upload.expiresAt());
    }

    /**
     * Confirms a pre-signed upload: the object must exist, respect the size limit and really be the
     * declared image type. A file that fails the check is deleted from storage.
     */
    @Override
    @Transactional
    public MediaAssetResponse completeUpload(String assetPublicId) {
        MediaAsset asset = find(assetPublicId);
        if (asset.isReady()) {
            return toResponse(asset);
        }
        StoredObject stored = storage.stat(asset.getStorageKey())
                .orElseThrow(() -> new BusinessRuleException(ErrorCode.MEDIA_NOT_READY,
                        "The file has not been uploaded yet."));
        MediaContentType detected = MediaContentType.detect(
                storage.readHead(asset.getStorageKey(), MediaContentType.SIGNATURE_BYTES)).orElse(null);
        if (stored.sizeBytes() > properties.maxUploadBytes() || detected == null
                || !detected.mimeType().equals(asset.getContentType())) {
            storage.delete(asset.getStorageKey());
            throw ValidationException.ofField("file",
                    "The uploaded file is not a valid " + asset.getContentType() + " image within the size limit",
                    "MediaContent");
        }
        asset.markReady(stored.sizeBytes());
        return toResponse(asset);
    }

    @Override
    @Transactional(readOnly = true)
    public MediaAssetResponse get(String assetPublicId) {
        return toResponse(find(assetPublicId));
    }

    @Override
    @Transactional(readOnly = true)
    public MediaAsset requireReady(String assetPublicId) {
        MediaAsset asset = find(assetPublicId);
        if (!asset.isReady()) {
            throw new BusinessRuleException(ErrorCode.MEDIA_NOT_READY,
                    "Media asset " + assetPublicId + " has not finished uploading.");
        }
        return asset;
    }

    private MediaAsset find(String publicId) {
        return repository.findByPublicId(publicId).orElseThrow(() -> NotFoundException.of("Media asset", publicId));
    }

    private void requireSize(long size, String field) {
        if (size <= 0 || size > properties.maxUploadBytes()) {
            throw ValidationException.ofField(field,
                    "must be between 1 byte and " + properties.maxUploadBytes() + " bytes", "Size");
        }
    }

    private String newKey(MediaContentType type) {
        ZonedDateTime now = ZonedDateTime.now(clock.withZone(ZoneOffset.UTC));
        return String.format("images/%04d/%02d/%s.%s", now.getYear(), now.getMonthValue(), UUID.randomUUID(),
                type.extension());
    }

    private MediaAssetResponse toResponse(MediaAsset asset) {
        return new MediaAssetResponse(asset.getPublicId(), asset.getStorageKey(), urlResolver.url(asset),
                asset.getContentType(), asset.getSizeBytes(), asset.getStatus(), asset.getCreatedAt());
    }

    private static ValidationException unsupportedType() {
        return ValidationException.ofField("file", "must be a JPEG, PNG or WebP image", "MediaType");
    }

    private static String sanitizeFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            return null;
        }
        String base = filename.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1).replaceAll("[^A-Za-z0-9._ -]", "_").strip();
        return base.length() > 255 ? base.substring(0, 255) : base;
    }
}
