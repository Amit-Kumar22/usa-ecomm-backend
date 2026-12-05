package com.biharibazaar.api.catalog.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.media.domain.MediaAsset;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;

import java.time.Instant;
import java.util.Objects;

@Getter
@AuditTrail
@Entity
@Table(name = "categories")
public class Category extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    private Category parent;

    @Column(name = "slug", nullable = false, length = 100)
    private String slug;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "image_asset_id")
    private MediaAsset image;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected Category() {
        // Required by JPA.
    }

    public Category(String slug, String name) {
        this.slug = Objects.requireNonNull(slug);
        this.name = Objects.requireNonNull(name);
        this.active = true;
    }

    public void update(String newName, String newDescription, Category newParent, MediaAsset newImage,
                       int newSortOrder, boolean newActive) {
        this.name = Objects.requireNonNull(newName);
        this.description = newDescription;
        this.parent = newParent;
        this.image = newImage;
        this.sortOrder = newSortOrder;
        this.active = newActive;
    }

    public void changeSlug(String newSlug) {
        this.slug = Objects.requireNonNull(newSlug);
    }

    public void softDelete(Instant now) {
        this.deletedAt = now;
        this.active = false;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }
}
