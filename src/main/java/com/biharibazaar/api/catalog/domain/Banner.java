package com.biharibazaar.api.catalog.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.media.domain.MediaAsset;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Objects;

/**
 * A scheduled home-screen banner linking to a product, category, collection or URL.
 */
@Getter
@AuditTrail
@Entity
@Table(name = "banners")
public class Banner extends BaseEntity {

    @Column(name = "title", nullable = false, length = 120)
    private String title;

    @Column(name = "subtitle", length = 255)
    private String subtitle;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "image_asset_id", nullable = false)
    private MediaAsset image;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "placement", nullable = false, length = 32)
    private Placement placement;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "link_type", nullable = false, length = 16)
    private LinkType linkType;

    @Column(name = "link_target", length = 512)
    private String linkTarget;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "starts_at")
    private Instant startsAt;

    @Column(name = "ends_at")
    private Instant endsAt;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected Banner() {
        // Required by JPA.
    }

    public Banner(BannerDetails details) {
        update(details);
    }

    public void update(BannerDetails details) {
        this.title = Objects.requireNonNull(details.title());
        this.subtitle = details.subtitle();
        this.image = Objects.requireNonNull(details.image());
        this.placement = Objects.requireNonNull(details.placement());
        this.linkType = Objects.requireNonNull(details.linkType());
        this.linkTarget = details.linkTarget();
        this.sortOrder = details.sortOrder();
        this.startsAt = details.startsAt();
        this.endsAt = details.endsAt();
        this.active = details.active();
    }

    public boolean isLive(Instant now) {
        return active && deletedAt == null
                && (startsAt == null || !now.isBefore(startsAt))
                && (endsAt == null || now.isBefore(endsAt));
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public void softDelete(Instant now) {
        this.deletedAt = now;
        this.active = false;
    }

    public enum Placement {
        HOME_HERO,
        HOME_STRIP
    }

    public enum LinkType {
        NONE,
        PRODUCT,
        CATEGORY,
        COLLECTION,
        URL
    }

    public record BannerDetails(String title, String subtitle, MediaAsset image, Placement placement, LinkType linkType,
                                String linkTarget, int sortOrder, Instant startsAt, Instant endsAt, boolean active) {
    }
}
