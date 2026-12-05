package com.biharibazaar.api.inventory.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.common.error.BusinessRuleException;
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
import java.util.Objects;

/**
 * A stock count correction on a batch. Small corrections apply immediately; those above the value
 * threshold wait for an ADMIN who did not request them.
 */
@Getter
@AuditTrail
@Entity
@Table(name = "stock_adjustments")
public class StockAdjustment extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "batch_id", nullable = false, updatable = false)
    private StockBatch batch;

    @Column(name = "quantity_delta", nullable = false, updatable = false)
    private int quantityDelta;

    @Column(name = "value_minor", nullable = false, updatable = false)
    private long valueMinor;

    @Column(name = "reason", nullable = false, length = 500, updatable = false)
    private String reason;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 16)
    private AdjustmentStatus status;

    @Column(name = "requested_by", nullable = false, length = 64, updatable = false)
    private String requestedBy;

    @Column(name = "decided_by", length = 64)
    private String decidedBy;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "decision_note", length = 500)
    private String decisionNote;

    protected StockAdjustment() {
        // Required by JPA.
    }

    public StockAdjustment(StockBatch batch, int quantityDelta, String reason, String requestedBy, boolean needsApproval) {
        this.batch = Objects.requireNonNull(batch);
        this.quantityDelta = quantityDelta;
        this.valueMinor = Math.multiplyExact((long) Math.abs(quantityDelta), batch.getUnitCostMinor());
        this.reason = Objects.requireNonNull(reason);
        this.requestedBy = Objects.requireNonNull(requestedBy);
        this.status = needsApproval ? AdjustmentStatus.PENDING_APPROVAL : AdjustmentStatus.APPLIED;
    }

    public void approve(String approver, String note, Instant now) {
        decide(approver, note, now);
        this.status = AdjustmentStatus.APPLIED;
    }

    public void reject(String approver, String note, Instant now) {
        decide(approver, note, now);
        this.status = AdjustmentStatus.REJECTED;
    }

    private void decide(String approver, String note, Instant now) {
        if (status != AdjustmentStatus.PENDING_APPROVAL) {
            throw new BusinessRuleException("This adjustment is already " + status + ".");
        }
        if (approver.equals(requestedBy)) {
            throw new BusinessRuleException("An adjustment must be approved by someone other than the requester.");
        }
        this.decidedBy = approver;
        this.decidedAt = now;
        this.decisionNote = note;
    }
}
