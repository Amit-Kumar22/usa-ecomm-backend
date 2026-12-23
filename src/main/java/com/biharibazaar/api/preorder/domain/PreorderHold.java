package com.biharibazaar.api.preorder.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;

import java.time.Instant;

/**
 * Units of an order line sold on pre-order. They hold no batch until {@link #allocated}.
 */
@Getter
@Entity
@Table(name = "preorder_holds")
public class PreorderHold {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_reference", nullable = false, updatable = false, length = 64)
    private String orderReference;

    @Column(name = "variant_id", nullable = false, updatable = false)
    private Long variantId;

    @Column(name = "quantity", nullable = false, updatable = false)
    private int quantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private PreorderHoldStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "allocated_at")
    private Instant allocatedAt;

    @Column(name = "released_at")
    private Instant releasedAt;

    @Column(name = "release_reason", length = 200)
    private String releaseReason;

    @Version
    private long version;

    protected PreorderHold() {
    }

    public PreorderHold(String orderReference, Long variantId, int quantity, Instant now) {
        this.orderReference = orderReference;
        this.variantId = variantId;
        this.quantity = quantity;
        this.status = PreorderHoldStatus.ACTIVE;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void confirm(Instant now) {
        if (status == PreorderHoldStatus.ACTIVE) {
            status = PreorderHoldStatus.CONFIRMED;
            updatedAt = now;
        }
    }

    public void allocated(Instant now) {
        status = PreorderHoldStatus.ALLOCATED;
        allocatedAt = now;
        updatedAt = now;
    }

    public void release(String reason, Instant now) {
        status = PreorderHoldStatus.RELEASED;
        releaseReason = reason == null ? null : reason.substring(0, Math.min(reason.length(), 200));
        releasedAt = now;
        updatedAt = now;
    }

    public boolean isOpen() {
        return status == PreorderHoldStatus.ACTIVE || status == PreorderHoldStatus.CONFIRMED;
    }
}
