package com.biharibazaar.api.inventory.domain;

import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/**
 * One immutable ledger entry. Hibernate never issues UPDATEs for it ({@link Immutable}) and
 * {@link com.biharibazaar.api.inventory.repository.StockMovementRepository} exposes no update or delete.
 * The actor is the audited {@code createdBy}.
 */
@Getter
@Entity
@Immutable
@Table(name = "stock_movements")
public class StockMovement extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "movement_type", nullable = false, length = 16)
    private MovementType movementType;

    @Column(name = "warehouse_id", nullable = false)
    private Long warehouseId;

    @Column(name = "variant_id", nullable = false)
    private Long variantId;

    @Column(name = "batch_id", nullable = false)
    private Long batchId;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Column(name = "available_delta", nullable = false)
    private int availableDelta;

    @Column(name = "reserved_delta", nullable = false)
    private int reservedDelta;

    @Column(name = "damaged_delta", nullable = false)
    private int damagedDelta;

    @Column(name = "available_after", nullable = false)
    private int availableAfter;

    @Column(name = "reserved_after", nullable = false)
    private int reservedAfter;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "reference_type", nullable = false, length = 24)
    private ReferenceType referenceType;

    @Column(name = "reference_id", length = 64)
    private String referenceId;

    @Column(name = "reason", length = 500)
    private String reason;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    protected StockMovement() {
        // Required by JPA.
    }

    public StockMovement(MovementType type, StockBatch batch, int quantity, StockBatch.Deltas deltas,
                         ReferenceType referenceType, String referenceId, String reason, Instant occurredAt) {
        this.movementType = type;
        this.warehouseId = batch.getWarehouse().getId();
        this.variantId = batch.getVariantId();
        this.batchId = batch.getId();
        this.quantity = quantity;
        this.availableDelta = deltas.available();
        this.reservedDelta = deltas.reserved();
        this.damagedDelta = deltas.damaged();
        this.availableAfter = deltas.availableAfter();
        this.reservedAfter = deltas.reservedAfter();
        this.referenceType = referenceType;
        this.referenceId = referenceId;
        this.reason = reason;
        this.occurredAt = occurredAt;
    }
}
