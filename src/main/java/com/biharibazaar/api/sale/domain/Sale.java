package com.biharibazaar.api.sale.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * A percentage off some products between two instants. {@code SaleRunner} applies and removes it.
 */
@Getter
@AuditTrail
@Entity
@Table(name = "sales")
public class Sale extends BaseEntity {

    @Column(name = "slug", nullable = false, length = 140)
    private String slug;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "banner_url", length = 500)
    private String bannerUrl;

    @Column(name = "percent_off", nullable = false, precision = 5, scale = 2)
    private BigDecimal percentOff;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private SaleStatus status;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "sale_products", joinColumns = @JoinColumn(name = "sale_id"))
    @Column(name = "product_id", nullable = false)
    private Set<Long> productIds = new LinkedHashSet<>();

    protected Sale() {
    }

    public Sale(String slug, Terms terms) {
        this.slug = Objects.requireNonNull(slug);
        this.status = SaleStatus.SCHEDULED;
        update(terms);
    }

    public void update(Terms terms) {
        if (status != SaleStatus.SCHEDULED) {
            throw new IllegalStateException("Only a scheduled sale can be changed");
        }
        this.name = terms.name();
        this.description = terms.description();
        this.bannerUrl = terms.bannerUrl();
        this.percentOff = terms.percentOff();
        this.startsAt = terms.startsAt();
        this.endsAt = terms.endsAt();
        this.productIds.clear();
        this.productIds.addAll(terms.productIds());
    }

    public void markRunning(Instant now) {
        this.status = SaleStatus.RUNNING;
        this.startedAt = now;
    }

    public void finish(SaleStatus finalStatus, Instant now) {
        if (finalStatus != SaleStatus.ENDED && finalStatus != SaleStatus.CANCELLED) {
            throw new IllegalArgumentException("A sale finishes as ENDED or CANCELLED");
        }
        this.status = finalStatus;
        this.endedAt = now;
    }

    public record Terms(String name, String description, String bannerUrl, BigDecimal percentOff, Instant startsAt,
                        Instant endsAt, Set<Long> productIds) {
    }
}
