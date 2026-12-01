package com.biharibazaar.api.shipping.domain;

import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;

import java.time.Instant;
import java.util.Objects;

/**
 * Units to take from one batch, and how many have been scanned.
 */
@Getter
@Entity
@Table(name = "shipment_picks")
public class ShipmentPick extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shipment_id", nullable = false, updatable = false)
    private Shipment shipment;

    @Column(name = "batch_id", nullable = false, updatable = false)
    private Long batchId;

    @Column(name = "variant_id", nullable = false, updatable = false)
    private Long variantId;

    @Column(name = "qty_required", nullable = false, updatable = false)
    private int qtyRequired;

    @Column(name = "qty_picked", nullable = false)
    private int qtyPicked;

    @Column(name = "picked_by", length = 64)
    private String pickedBy;

    @Column(name = "picked_at")
    private Instant pickedAt;

    protected ShipmentPick() {
        // Required by JPA.
    }

    ShipmentPick(Shipment shipment, Long batchId, Long variantId, int qtyRequired) {
        this.shipment = Objects.requireNonNull(shipment);
        this.batchId = Objects.requireNonNull(batchId);
        this.variantId = Objects.requireNonNull(variantId);
        this.qtyRequired = qtyRequired;
    }

    public int remaining() {
        return qtyRequired - qtyPicked;
    }

    public void pick(int quantity, String userPublicId, Instant now) {
        if (quantity <= 0 || quantity > remaining()) {
            throw new BusinessRuleException(ErrorCode.PICK_MISMATCH,
                    "Only " + remaining() + " more needed from this batch, not " + quantity + ".");
        }
        this.qtyPicked += quantity;
        this.pickedBy = userPublicId;
        this.pickedAt = now;
    }
}
