package com.biharibazaar.api.returns.domain;

import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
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
import java.util.List;
import java.util.Map;
import java.util.Set;

@Getter
@Entity
@Table(name = "return_requests")
public class ReturnRequest extends BaseEntity {

    @Column(name = "order_id", nullable = false, updatable = false)
    private Long orderId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private ReturnStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason", nullable = false, length = 24, updatable = false)
    private ReturnReason reason;

    @Column(name = "comment", length = 1000, updatable = false)
    private String comment;

    @Enumerated(EnumType.STRING)
    @Column(name = "refund_method", nullable = false, length = 16, updatable = false)
    private RefundMethod refundMethod;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency", nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(name = "items_value_minor", nullable = false, updatable = false)
    private long itemsValueMinor;

    @Column(name = "restocking_fee_minor", nullable = false, updatable = false)
    private long restockingFeeMinor;

    @Column(name = "shipping_fee_minor", nullable = false, updatable = false)
    private long shippingFeeMinor;

    @Column(name = "refund_amount_minor")
    private Long refundAmountMinor;

    @Column(name = "staff_note", length = 1000)
    private String staffNote;

    @Column(name = "label_file_key", length = 200)
    private String labelFileKey;

    @Column(name = "label_content_type", length = 64)
    private String labelContentType;

    @Column(name = "return_carrier", length = 60)
    private String returnCarrier;

    @Column(name = "return_tracking", length = 80)
    private String returnTracking;

    @Column(name = "customer_shipped_at")
    private Instant customerShippedAt;

    @Column(name = "decided_by", length = 64)
    private String decidedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "received_at")
    private Instant receivedAt;

    @Column(name = "refunded_at")
    private Instant refundedAt;

    @Column(name = "refund_id")
    private Long refundId;

    @OneToMany(mappedBy = "returnRequest", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<ReturnRequestItem> items = new ArrayList<>();

    protected ReturnRequest() {
    }

    public ReturnRequest(Long orderId, Long userId, ReturnReason reason, String comment, RefundMethod method,
                         String currency, Map<Long, Integer> quantities, Fees fees) {
        this.orderId = orderId;
        this.userId = userId;
        this.reason = reason;
        this.comment = comment;
        this.refundMethod = method;
        this.currency = currency;
        this.itemsValueMinor = fees.itemsValueMinor();
        this.restockingFeeMinor = fees.restockingFeeMinor();
        this.shippingFeeMinor = fees.shippingFeeMinor();
        this.status = ReturnStatus.REQUESTED;
        quantities.forEach((itemId, quantity) -> items.add(new ReturnRequestItem(this, itemId, quantity)));
    }

    /** What the customer gets back unless staff choose another amount. */
    public long expectedRefundMinor() {
        return Math.max(0, itemsValueMinor - restockingFeeMinor - shippingFeeMinor);
    }

    public void approve(String staffId, String note, Instant now) {
        require(Set.of(ReturnStatus.REQUESTED), "Only a new request can be approved.");
        status = ReturnStatus.APPROVED;
        decidedBy = staffId;
        staffNote = note;
        approvedAt = now;
    }

    public void reject(String staffId, String note) {
        require(Set.of(ReturnStatus.REQUESTED, ReturnStatus.APPROVED), "This return can no longer be rejected.");
        status = ReturnStatus.REJECTED;
        decidedBy = staffId;
        staffNote = note;
    }

    public void cancel() {
        require(Set.of(ReturnStatus.REQUESTED, ReturnStatus.APPROVED), "This return can no longer be cancelled.");
        status = ReturnStatus.CANCELLED;
    }

    /** @return the earlier label's file key, to delete, or null */
    public String label(String fileKey, String contentType, String carrier, String tracking) {
        require(Set.of(ReturnStatus.APPROVED, ReturnStatus.SHIPPED_BACK), "Approve the return before adding a label.");
        String old = labelFileKey;
        if (fileKey != null) {
            labelFileKey = fileKey;
            labelContentType = contentType;
        }
        returnCarrier = carrier;
        returnTracking = tracking;
        return fileKey == null ? null : old;
    }

    public void shippedBack(String carrier, String tracking, Instant now) {
        require(Set.of(ReturnStatus.APPROVED), "The return must be approved first.");
        status = ReturnStatus.SHIPPED_BACK;
        if (carrier != null) {
            returnCarrier = carrier;
        }
        if (tracking != null) {
            returnTracking = tracking;
        }
        customerShippedAt = now;
    }

    public void received(String staffId, String note, Instant now) {
        require(Set.of(ReturnStatus.APPROVED, ReturnStatus.SHIPPED_BACK), "The return must be approved first.");
        status = ReturnStatus.RECEIVED;
        receivedAt = now;
        decidedBy = staffId;
        if (note != null) {
            staffNote = note;
        }
    }

    public void refunded(long amountMinor, Long refundId, String staffId, String note, Instant now) {
        require(Set.of(ReturnStatus.RECEIVED), "Receive the items before refunding.");
        status = ReturnStatus.REFUNDED;
        refundAmountMinor = amountMinor;
        this.refundId = refundId;
        refundedAt = now;
        decidedBy = staffId;
        if (note != null) {
            staffNote = note;
        }
    }

    private void require(Set<ReturnStatus> allowed, String message) {
        if (!allowed.contains(status)) {
            throw new ConflictException(ErrorCode.CONFLICT, message);
        }
    }

    public record Fees(long itemsValueMinor, long restockingFeeMinor, long shippingFeeMinor) {
    }
}
