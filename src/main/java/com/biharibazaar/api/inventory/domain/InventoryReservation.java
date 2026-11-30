package com.biharibazaar.api.inventory.domain;

import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Objects;

/**
 * Stock of one batch held for one order.
 */
@Getter
@Entity
@Table(name = "inventory_reservations")
public class InventoryReservation extends BaseEntity {

    @Column(name = "order_reference", nullable = false, length = 64, updatable = false)
    private String orderReference;

    @Column(name = "warehouse_id", nullable = false, updatable = false)
    private Long warehouseId;

    @Column(name = "variant_id", nullable = false, updatable = false)
    private Long variantId;

    @Column(name = "batch_id", nullable = false, updatable = false)
    private Long batchId;

    @Column(name = "quantity", nullable = false, updatable = false)
    private int quantity;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 16)
    private ReservationStatus status;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "close_reason", length = 255)
    private String closeReason;

    protected InventoryReservation() {
        // Required by JPA.
    }

    public InventoryReservation(String orderReference, StockBatch batch, int quantity, Instant expiresAt) {
        this.orderReference = Objects.requireNonNull(orderReference);
        this.warehouseId = batch.getWarehouse().getId();
        this.variantId = batch.getVariantId();
        this.batchId = batch.getId();
        this.quantity = quantity;
        this.status = ReservationStatus.ACTIVE;
        this.expiresAt = Objects.requireNonNull(expiresAt);
    }

    public void confirm() {
        this.status = ReservationStatus.CONFIRMED;
        this.expiresAt = null;
    }

    /**
     * Undoes {@link #confirm()}: the hold can expire again.
     */
    public void resumeExpiry(Instant newExpiresAt) {
        this.status = ReservationStatus.ACTIVE;
        this.expiresAt = Objects.requireNonNull(newExpiresAt);
    }

    public void close(ReservationStatus finalStatus, String reason, Instant now) {
        this.status = finalStatus;
        this.closeReason = reason;
        this.closedAt = now;
    }
}
