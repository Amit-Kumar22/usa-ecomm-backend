package com.biharibazaar.api.issue.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.domain.OrderItem;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A customer's report about damaged, wrong or missing items. Food cannot be returned, so an admin
 * approves a refund or a replacement instead. Each report is decided once.
 */
@Getter
@AuditTrail
@Entity
@Table(name = "order_issues")
public class OrderIssue extends BaseEntity {

    @Column(name = "order_id", nullable = false, updatable = false)
    private Long orderId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "type", nullable = false, length = 16, updatable = false)
    private IssueType type;

    @Column(name = "description", nullable = false, length = 2000, updatable = false)
    private String description;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 24)
    private IssueStatus status;

    @Column(name = "resolution_note", length = 1000)
    private String resolutionNote;

    @Column(name = "decided_by", length = 64)
    private String decidedBy;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "refund_id")
    private Long refundId;

    @Column(name = "reshipment_id")
    private Long reshipmentId;

    @OneToMany(mappedBy = "issue", cascade = CascadeType.PERSIST)
    @OrderBy("id ASC")
    private List<OrderIssueItem> items = new ArrayList<>();

    protected OrderIssue() {
        // Required by JPA.
    }

    public OrderIssue(CustomerOrder order, IssueType type, String description, List<Line> lines) {
        this.orderId = Objects.requireNonNull(order.getId());
        this.userId = order.getUserId();
        this.type = Objects.requireNonNull(type);
        this.description = Objects.requireNonNull(description);
        this.status = IssueStatus.OPEN;
        lines.forEach(line -> items.add(new OrderIssueItem(this, line)));
    }

    /**
     * @param exchange the size wanted instead, for SIZE_EXCHANGE only
     */
    public record Line(OrderItem item, int quantity, ExchangeVariant exchange) {
    }

    public record ExchangeVariant(Long id, String publicId, String sku, String variantName) {
    }

    public List<OrderIssueItem> getItems() {
        return Collections.unmodifiableList(items);
    }

    public void requireOpen() {
        if (status != IssueStatus.OPEN) {
            throw new ConflictException(ErrorCode.ISSUE_ALREADY_DECIDED, "This report was already decided: " + status + ".");
        }
    }

    public void approveRefund(Long newRefundId, String staffId, String note, Instant now) {
        decide(IssueStatus.REFUND_APPROVED, staffId, note, now);
        this.refundId = Objects.requireNonNull(newRefundId);
    }

    public void approveReship(Long shipmentId, String staffId, String note, Instant now) {
        if (type == IssueType.SIZE_EXCHANGE) {
            throw new ConflictException(ErrorCode.ISSUE_NOT_ALLOWED,
                    "Sending the same size again does not fix a size problem. Approve the exchange instead.");
        }
        decide(IssueStatus.RESHIP_APPROVED, staffId, note, now);
        this.reshipmentId = Objects.requireNonNull(shipmentId);
    }

    /**
     * @param shipmentId the parcel with the new sizes
     */
    public void approveExchange(Long shipmentId, String staffId, String note, Instant now) {
        requireExchange();
        decide(IssueStatus.EXCHANGE_APPROVED, staffId, note, now);
        this.reshipmentId = Objects.requireNonNull(shipmentId);
    }

    public void requireExchange() {
        if (type != IssueType.SIZE_EXCHANGE) {
            throw new ConflictException(ErrorCode.ISSUE_NOT_ALLOWED, "Only a size exchange report can be approved as an "
                    + "exchange.");
        }
    }

    public void reject(String staffId, String note, Instant now) {
        decide(IssueStatus.REJECTED, staffId, note, now);
    }

    private void decide(IssueStatus decision, String staffId, String note, Instant now) {
        requireOpen();
        this.status = decision;
        this.decidedBy = Objects.requireNonNull(staffId);
        this.resolutionNote = Objects.requireNonNull(note);
        this.decidedAt = now;
    }
}
