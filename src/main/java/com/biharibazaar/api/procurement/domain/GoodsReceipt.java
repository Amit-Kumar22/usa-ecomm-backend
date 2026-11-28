package com.biharibazaar.api.procurement.domain;

import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.inventory.domain.Warehouse;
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
 * A delivery received at the warehouse against a purchase order (GRN).
 */
@Getter
@Entity
@Table(name = "goods_receipts")
public class GoodsReceipt extends BaseEntity {

    @Column(name = "grn_number", nullable = false, length = 32, updatable = false)
    private String grnNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "purchase_order_id", nullable = false, updatable = false)
    private PurchaseOrder purchaseOrder;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false, updatable = false)
    private Warehouse warehouse;

    @Column(name = "received_at", nullable = false, updatable = false)
    private Instant receivedAt;

    @Column(name = "notes", length = 1000)
    private String notes;

    protected GoodsReceipt() {
        // Required by JPA.
    }

    public GoodsReceipt(String grnNumber, PurchaseOrder purchaseOrder, Instant receivedAt, String notes) {
        this.grnNumber = Objects.requireNonNull(grnNumber);
        this.purchaseOrder = Objects.requireNonNull(purchaseOrder);
        this.warehouse = purchaseOrder.getWarehouse();
        this.receivedAt = Objects.requireNonNull(receivedAt);
        this.notes = notes;
    }
}
