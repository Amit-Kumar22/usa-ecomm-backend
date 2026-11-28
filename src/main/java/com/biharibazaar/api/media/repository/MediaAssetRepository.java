package com.biharibazaar.api.media.repository;

import com.biharibazaar.api.media.domain.MediaAsset;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface MediaAssetRepository extends JpaRepository<MediaAsset, Long> {

    Optional<MediaAsset> findByPublicId(String publicId);

    Optional<MediaAsset> findByStorageKey(String storageKey);
}
