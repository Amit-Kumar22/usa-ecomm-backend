package com.biharibazaar.api.media.service;

import com.biharibazaar.api.media.domain.MediaAsset;
import com.biharibazaar.api.media.dto.MediaAssetResponse;
import com.biharibazaar.api.media.dto.PresignedUploadRequest;
import com.biharibazaar.api.media.dto.PresignedUploadResponse;
import org.springframework.web.multipart.MultipartFile;

/**
 * Image uploads: direct multipart upload, or pre-signed upload followed by a completion call.
 * Every file is checked for real type (JPEG, PNG, WebP by magic bytes) and size.
 */
public interface MediaService {

    MediaAssetResponse upload(MultipartFile file);

    PresignedUploadResponse createPresignedUpload(PresignedUploadRequest request);

    MediaAssetResponse completeUpload(String assetPublicId);

    MediaAssetResponse get(String assetPublicId);

    /**
     * For other modules attaching media: the asset must exist and be READY.
     */
    MediaAsset requireReady(String assetPublicId);
}
