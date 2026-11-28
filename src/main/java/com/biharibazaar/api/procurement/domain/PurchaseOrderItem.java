package com.biharibazaar.api.procurement.domain;

import com.biharibazaar.api.catalog.domain.ProductVariant;
import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.common.error.BusinessRuleException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;

import java.util.Objects;

@Getter
@Entity
@Table(name = "purchase_order_items")
public class PurchaseOrderItem extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "purchase_order_id", nullable = false, updatable = false)
    private PurchaseOrder purchaseOrder;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "variant_id", nullable = false, updatable = false)
    private ProductVariant variant;

    @Column(name = "qty_ordered", nullable = false)
    private int qtyOrdered;

    @Column(name = "qty_received", nullable = false)
    private int qtyReceived;

    @Column(name = "unit_cost_minor", nullable = false)
    private long unitCostMinor;

    protected PurchaseOrderItem() {
        // Required by JPA.
    }

    PurchaseOrderItem(PurchaseOrder purchaseOrder, ProductVariant variant, int qtyOrdered, long unitCostMinor) {
        this.purchaseOrder = Objects.requireNonNull(purchaseOrder);
        this.variant = Objects.requireNonNull(variant);
        this.qtyOrdered = qtyOrdered;
        this.unitCostMinor = unitCostMinor;
    }

    void change(int newQtyOrdered, long newUnitCostMinor) {
        this.qtyOrdered = newQtyOrdered;
        this.unitCostMinor = newUnitCostMinor;
    }

    public int remaining() {
        return qtyOrdered - qtyReceived;
    }

    public long lineTotalMinor() {
        return Math.multiplyExact(unitCostMinor, (long) qtyOrdered);
    }

    public void receive(int quantity) {
        if (quantity <= 0 || quantity > remaining()) {
            throw new BusinessRuleException("Cannot receive " + quantity + " of " + variant.getSku()
                    + "; " + remaining() + " outstanding on this purchase order.");
        }
        qtyReceived += quantity;
    }
}
