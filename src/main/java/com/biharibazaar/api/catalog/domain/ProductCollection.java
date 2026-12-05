package com.biharibazaar.api.catalog.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.media.domain.MediaAsset;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.Getter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * A curated, manually ordered list of products such as "Chhath Special" or "Best Sellers".
 */
@Getter
@AuditTrail
@Entity
@Table(name = "collections")
public class ProductCollection extends BaseEntity {

    @Column(name = "slug", nullable = false, length = 100)
    private String slug;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "image_asset_id")
    private MediaAsset image;

    @Column(name = "show_on_home", nullable = false)
    private boolean showOnHome;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @ElementCollection
    @CollectionTable(name = "collection_products", joinColumns = @JoinColumn(name = "collection_id"))
    @OrderColumn(name = "position")
    @Column(name = "product_id", nullable = false)
    private List<Long> productIds = new ArrayList<>();

    protected ProductCollection() {
        // Required by JPA.
    }

    public ProductCollection(String slug, String name) {
        this.slug = Objects.requireNonNull(slug);
        this.name = Objects.requireNonNull(name);
        this.active = true;
    }

    public void update(String newName, String newDescription, MediaAsset newImage, boolean newShowOnHome,
                       int newSortOrder, boolean newActive) {
        this.name = Objects.requireNonNull(newName);
        this.description = newDescription;
        this.image = newImage;
        this.showOnHome = newShowOnHome;
        this.sortOrder = newSortOrder;
        this.active = newActive;
    }

    public void changeSlug(String newSlug) {
        this.slug = Objects.requireNonNull(newSlug);
    }

    public List<Long> getProductIds() {
        return Collections.unmodifiableList(productIds);
    }

    public void replaceProducts(List<Long> orderedProductIds) {
        productIds.clear();
        productIds.addAll(orderedProductIds);
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public void softDelete(Instant now) {
        this.deletedAt = now;
        this.active = false;
    }
}
