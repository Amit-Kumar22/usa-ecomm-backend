package com.biharibazaar.api.payment.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.common.money.Money;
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

import java.util.Objects;

/**
 * A refund of one payment. Its publicId is also the PayPal request id, so repeating the call can never
 * refund twice.
 */
@Getter
@AuditTrail
@Entity
@Table(name = "refunds")
public class Refund extends BaseEntity {

    /** Clients cannot send a key with a colon. */
    public static final String AUTOMATIC_KEY_PREFIX = "auto:";
    public static final String REQUESTED_IN_PAYPAL = "PAYPAL";

    @Column(name = "order_id", nullable = false, updatable = false)
    private Long orderId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false, updatable = false)
    private Payment payment;

    @Column(name = "idempotency_key", length = 128, updatable = false)
    private String idempotencyKey;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "request_hash", length = 64, updatable = false)
    private String requestHash;

    @Column(name = "paypal_refund_id", length = 64)
    private String paypalRefundId;

    @Column(name = "amount_minor", nullable = false, updatable = false)
    private long amountMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency", nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(name = "reason", nullable = false, length = 255, updatable = false)
    private String reason;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 16)
    private RefundStatus status;

    @Column(name = "failure_reason", length = 128)
    private String failureReason;

    @Column(name = "requested_by", nullable = false, length = 64, updatable = false)
    private String requestedBy;

    protected Refund() {
        // Required by JPA.
    }

    /**
     * @param idempotencyKey null, like {@code requestHash}, for a refund made in the PayPal dashboard
     */
    public Refund(Payment payment, Money amount, String reason, String requestedBy, String idempotencyKey,
                  String requestHash) {
        this.orderId = payment.getOrderId();
        this.payment = payment;
        this.amountMinor = amount.amountMinor();
        this.currency = amount.currency();
        this.reason = Objects.requireNonNull(reason);
        this.requestedBy = Objects.requireNonNull(requestedBy);
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
        this.status = RefundStatus.PENDING;
    }

    /** Started by the system (a cancelled order or an approved issue), not through the refund API. */
    public boolean isAutomatic() {
        return idempotencyKey != null && idempotencyKey.startsWith(AUTOMATIC_KEY_PREFIX);
    }

    public Money amount() {
        return Money.ofMinor(amountMinor, currency);
    }

    public void update(String newPaypalRefundId, RefundStatus newStatus, String newFailureReason) {
        if (newPaypalRefundId != null) {
            this.paypalRefundId = newPaypalRefundId;
        }
        this.status = Objects.requireNonNull(newStatus);
        this.failureReason = newFailureReason == null || newFailureReason.length() <= 128
                ? newFailureReason : newFailureReason.substring(0, 128);
    }
}
