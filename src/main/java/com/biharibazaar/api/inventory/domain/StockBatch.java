package com.biharibazaar.api.inventory.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ErrorCode;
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
import java.time.LocalDate;
import java.util.Objects;

/**
 * A received lot of one variant in one warehouse, with its own cost and, for food, its expiry date.
 *
 * <p>Quantities: {@code qtyAvailable} is good stock on hand (it includes reserved units),
 * {@code qtyReserved} is held for orders, {@code qtyDamaged} has been written off. Every change goes
 * through {@link #apply}, which enforces the invariants also checked by the database, and is
 * recorded in the stock ledger by the caller. Mutations must happen on a row locked FOR UPDATE.
 */
@Getter
@AuditTrail
@Entity
@Table(name = "stock_batches")
public class StockBatch extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false, updatable = false)
    private Warehouse warehouse;

    @Column(name = "variant_id", nullable = false, updatable = false)
    private Long variantId;

    @Column(name = "supplier_id", updatable = false)
    private Long supplierId;

    @Column(name = "goods_receipt_id", updatable = false)
    private Long goodsReceiptId;

    @Column(name = "po_item_id", updatable = false)
    private Long poItemId;

    @Column(name = "batch_no", nullable = false, length = 64, updatable = false)
    private String batchNo;

    @Column(name = "manufacturing_date", updatable = false)
    private LocalDate manufacturingDate;

    /** {@code null} for goods that do not expire, such as clothing. */
    @Column(name = "expiry_date", updatable = false)
    private LocalDate expiryDate;

    @Column(name = "qty_received", nullable = false, updatable = false)
    private int qtyReceived;

    @Column(name = "qty_available", nullable = false)
    private int qtyAvailable;

    @Column(name = "qty_reserved", nullable = false)
    private int qtyReserved;

    @Column(name = "qty_damaged", nullable = false)
    private int qtyDamaged;

    @Column(name = "unit_cost_minor", nullable = false, updatable = false)
    private long unitCostMinor;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "qc_status", nullable = false, length = 16)
    private QcStatus qcStatus;

    @Column(name = "qc_notes", length = 500)
    private String qcNotes;

    @Column(name = "qc_checked_at")
    private Instant qcCheckedAt;

    @Column(name = "qc_checked_by", length = 64)
    private String qcCheckedBy;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 16)
    private BatchStatus status;

    protected StockBatch() {
        // Required by JPA.
    }

    public StockBatch(Warehouse warehouse, Long variantId, Receipt receipt) {
        this.warehouse = Objects.requireNonNull(warehouse);
        this.variantId = Objects.requireNonNull(variantId);
        this.supplierId = receipt.supplierId();
        this.goodsReceiptId = receipt.goodsReceiptId();
        this.poItemId = receipt.poItemId();
        this.batchNo = Objects.requireNonNull(receipt.batchNo());
        this.manufacturingDate = receipt.manufacturingDate();
        this.expiryDate = receipt.expiryDate();
        this.qtyReceived = receipt.quantity();
        this.qtyAvailable = receipt.quantity();
        this.unitCostMinor = receipt.unitCostMinor();
        this.qcStatus = QcStatus.PENDING;
        this.status = BatchStatus.ACTIVE;
    }

    /**
     * Units that can still be promised to new orders (ignores sellability rules such as QC and expiry).
     */
    public int free() {
        return qtyAvailable - qtyReserved;
    }

    /**
     * Sellable on the storefront: QC passed, not marked expired, and either without an expiry date or
     * expiring on or after {@code cutoff} (today + delivery transit + minimum remaining shelf life).
     */
    public boolean isSellable(LocalDate cutoff) {
        return status == BatchStatus.ACTIVE && qcStatus == QcStatus.PASSED
                && (expiryDate == null || !expiryDate.isBefore(cutoff))
                && warehouse.isActive();
    }

    public Deltas apply(int availableDelta, int reservedDelta, int damagedDelta) {
        int newAvailable = qtyAvailable + availableDelta;
        int newReserved = qtyReserved + reservedDelta;
        int newDamaged = qtyDamaged + damagedDelta;
        if (newAvailable < 0 || newReserved < 0 || newDamaged < 0 || newReserved > newAvailable) {
            throw new BusinessRuleException(ErrorCode.INSUFFICIENT_STOCK, "Batch " + batchNo + " has " + qtyAvailable
                    + " on hand with " + qtyReserved + " reserved; this change is not possible.");
        }
        qtyAvailable = newAvailable;
        qtyReserved = newReserved;
        qtyDamaged = newDamaged;
        return new Deltas(availableDelta, reservedDelta, damagedDelta, qtyAvailable, qtyReserved);
    }

    public void recordQc(QcStatus result, String notes, String checkedBy, Instant now) {
        if (qcStatus != QcStatus.PENDING) {
            throw new BusinessRuleException("Batch " + batchNo + " has already been quality-checked (" + qcStatus + ").");
        }
        if (result == QcStatus.PENDING) {
            throw new BusinessRuleException("QC result must be PASSED or FAILED.");
        }
        this.qcStatus = result;
        this.qcNotes = notes;
        this.qcCheckedBy = checkedBy;
        this.qcCheckedAt = now;
    }

    public void markExpired() {
        this.status = BatchStatus.EXPIRED;
    }

    public record Receipt(Long supplierId, Long goodsReceiptId, Long poItemId, String batchNo,
                          LocalDate manufacturingDate, LocalDate expiryDate, int quantity, long unitCostMinor) {
    }

    /**
     * Applied changes and resulting balances, as written to the ledger.
     */
    public record Deltas(int available, int reserved, int damaged, int availableAfter, int reservedAfter) {
    }
}
