package com.biharibazaar.api.cms.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;

import java.time.Instant;
import java.util.Objects;

@Getter
@AuditTrail
@Entity
@Table(name = "static_pages")
public class StaticPage extends BaseEntity {

    @Column(name = "slug", nullable = false, length = 32, updatable = false)
    private String slug;

    @Column(name = "title", nullable = false, length = 120)
    private String title;

    @Column(name = "body", nullable = false, columnDefinition = "MEDIUMTEXT")
    private String body;

    @Column(name = "seo_title", length = 70)
    private String seoTitle;

    @Column(name = "seo_description", length = 170)
    private String seoDescription;

    @Column(name = "published", nullable = false)
    private boolean published;

    @Column(name = "published_at")
    private Instant publishedAt;

    protected StaticPage() {
        // Required by JPA.
    }

    public StaticPage(PageSlug page) {
        this.slug = page.slug();
    }

    public void update(Content content, Instant now) {
        this.title = Objects.requireNonNull(content.title());
        this.body = Objects.requireNonNull(content.body());
        this.seoTitle = content.seoTitle();
        this.seoDescription = content.seoDescription();
        if (content.published() && !published) {
            publishedAt = now;
        }
        if (!content.published()) {
            publishedAt = null;
        }
        this.published = content.published();
    }

    public record Content(String title, String body, String seoTitle, String seoDescription, boolean published) {
    }
}
