package com.biharibazaar.api.media.domain;

import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.Objects;

/**
 * An uploaded file in object storage. Only READY assets can be attached to catalog entities.
 */
@Getter
@Entity
@Table(name = "media_assets")
public class MediaAsset extends BaseEntity {

    @Column(name = "storage_key", nullable = false, length = 255, updatable = false)
    private String storageKey;

    @Column(name = "content_type", nullable = false, length = 64)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "original_filename", length = 255, updatable = false)
    private String originalFilename;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 16)
    private Status status;

    protected MediaAsset() {
        // Required by JPA.
    }

    private MediaAsset(String storageKey, MediaContentType type, long sizeBytes, String originalFilename, Status status) {
        this.storageKey = Objects.requireNonNull(storageKey);
        this.contentType = type.mimeType();
        this.sizeBytes = sizeBytes;
        this.originalFilename = originalFilename;
        this.status = status;
    }

    public static MediaAsset uploaded(String storageKey, MediaContentType type, long sizeBytes, String originalFilename) {
        return new MediaAsset(storageKey, type, sizeBytes, originalFilename, Status.READY);
    }

    public static MediaAsset pending(String storageKey, MediaContentType type, long declaredSize, String originalFilename) {
        return new MediaAsset(storageKey, type, declaredSize, originalFilename, Status.PENDING);
    }

    public boolean isReady() {
        return status == Status.READY;
    }

    public void markReady(long actualSize) {
        this.sizeBytes = actualSize;
        this.status = Status.READY;
    }

    public enum Status {
        PENDING,
        READY
    }
}
