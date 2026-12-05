package com.biharibazaar.api.procurement.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.catalog.domain.ProductVariant;
import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.inventory.domain.Warehouse;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * An order placed with a Bihar supplier, priced in INR. Items are editable only while DRAFT; the
 * received quantities are driven by goods receipts.
 */
@Getter
@AuditTrail
@Entity
@Table(name = "purchase_orders")
public class PurchaseOrder extends BaseEntity {

    public static final String CURRENCY = "INR";

    @Column(name = "po_number", nullable = false, length = 32, updatable = false)
    private String poNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "supplier_id", nullable = false)
    private Supplier supplier;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false)
    private Warehouse warehouse;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 24)
    private PurchaseOrderStatus status;

    @Column(name = "expected_date")
    private LocalDate expectedDate;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency", nullable = false, length = 3)
    private String currency = CURRENCY;

    @Column(name = "total_amount_minor", nullable = false)
    private long totalAmountMinor;

    @Column(name = "notes", length = 1000)
    private String notes;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancel_reason", length = 500)
    private String cancelReason;

    @OneToMany(mappedBy = "purchaseOrder", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<PurchaseOrderItem> items = new ArrayList<>();

    protected PurchaseOrder() {
        // Required by JPA.
    }

    public PurchaseOrder(String poNumber, Supplier supplier, Warehouse warehouse) {
        this.poNumber = Objects.requireNonNull(poNumber);
        this.supplier = Objects.requireNonNull(supplier);
        this.warehouse = Objects.requireNonNull(warehouse);
        this.status = PurchaseOrderStatus.DRAFT;
    }

    public List<PurchaseOrderItem> getItems() {
        return Collections.unmodifiableList(items);
    }

    public void updateDraft(Supplier newSupplier, Warehouse newWarehouse, LocalDate newExpectedDate, String newNotes,
                            List<Line> lines) {
        requireStatus(PurchaseOrderStatus.DRAFT, "edited");
        this.supplier = Objects.requireNonNull(newSupplier);
        this.warehouse = Objects.requireNonNull(newWarehouse);
        this.expectedDate = newExpectedDate;
        this.notes = newNotes;
        List<PurchaseOrderItem> kept = new ArrayList<>();
        for (Line line : lines) {
            PurchaseOrderItem item = items.stream()
                    .filter(existing -> existing.getVariant().equals(line.variant()))
                    .findFirst()
                    .orElseGet(() -> new PurchaseOrderItem(this, line.variant(), line.quantity(), line.unitCostMinor()));
            item.change(line.quantity(), line.unitCostMinor());
            kept.add(item);
        }
        items.retainAll(kept);
        for (PurchaseOrderItem item : kept) {
            if (!items.contains(item)) {
                items.add(item);
            }
        }
        recalculateTotal();
    }

    public void send(Instant now) {
        requireStatus(PurchaseOrderStatus.DRAFT, "sent");
        if (items.isEmpty()) {
            throw new BusinessRuleException("A purchase order needs at least one item before it can be sent.");
        }
        this.status = PurchaseOrderStatus.SENT;
        this.sentAt = now;
    }

    public void cancel(String reason, Instant now) {
        if (status != PurchaseOrderStatus.DRAFT && status != PurchaseOrderStatus.SENT) {
            throw new BusinessRuleException("Only DRAFT or SENT purchase orders without receipts can be cancelled; this one is "
                    + status + ".");
        }
        this.status = PurchaseOrderStatus.CANCELLED;
        this.cancelledAt = now;
        this.cancelReason = reason;
    }

    public boolean canReceive() {
        return status == PurchaseOrderStatus.SENT || status == PurchaseOrderStatus.PARTIALLY_RECEIVED;
    }

    /**
     * Re-derives the status after goods were received against this order.
     */
    public void refreshReceiptStatus() {
        boolean all = items.stream().allMatch(item -> item.remaining() == 0);
        boolean any = items.stream().anyMatch(item -> item.getQtyReceived() > 0);
        if (all) {
            status = PurchaseOrderStatus.RECEIVED;
        } else if (any) {
            status = PurchaseOrderStatus.PARTIALLY_RECEIVED;
        }
    }

    private void recalculateTotal() {
        totalAmountMinor = items.stream().mapToLong(PurchaseOrderItem::lineTotalMinor).reduce(0L, Math::addExact);
    }

    private void requireStatus(PurchaseOrderStatus required, String action) {
        if (status != required) {
            throw new BusinessRuleException("Only " + required + " purchase orders can be " + action + "; this one is "
                    + status + ".");
        }
    }

    public record Line(ProductVariant variant, int quantity, long unitCostMinor) {
    }
}
