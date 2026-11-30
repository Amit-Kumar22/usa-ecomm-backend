package com.biharibazaar.api.payment.domain;

import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.common.money.Money;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Objects;

/**
 * One attempt to pay for an order. Only change it while holding the lock on its order. At most one
 * attempt per order is open; starting another closes the earlier one as superseded.
 */
@Getter
@Entity
@Table(name = "payments")
public class Payment extends BaseEntity {

    public static final String SUPERSEDED = "SUPERSEDED";
    private static final String GATEWAY_PAYPAL = "PAYPAL";
    private static final int MAX_REASON_LENGTH = 128;

    @Column(name = "order_id", nullable = false, updatable = false)
    private Long orderId;

    @Column(name = "gateway", nullable = false, length = 16, updatable = false)
    private String gateway = GATEWAY_PAYPAL;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "platform", nullable = false, length = 16, updatable = false)
    private PaymentPlatform platform;

    @Column(name = "idempotency_key", nullable = false, length = 128, updatable = false)
    private String idempotencyKey;

    @Column(name = "paypal_order_id", length = 64)
    private String paypalOrderId;

    @Column(name = "paypal_capture_id", length = 64)
    private String paypalCaptureId;

    @Column(name = "payer_id", length = 64)
    private String payerId;

    @Column(name = "payer_email", length = 254)
    private String payerEmail;

    @Column(name = "amount_minor", nullable = false, updatable = false)
    private long amountMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency", nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(name = "captured_amount_minor")
    private Long capturedAmountMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "captured_currency", length = 3)
    private String capturedCurrency;

    @Column(name = "refunded_amount_minor", nullable = false)
    private long refundedAmountMinor;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 24)
    private PaymentStatus status;

    @Column(name = "failure_reason", length = MAX_REASON_LENGTH)
    private String failureReason;

    @Column(name = "approve_url", length = 2048)
    private String approveUrl;

    @Column(name = "settles_order", nullable = false)
    private boolean settlesOrder;

    @Column(name = "captured_at")
    private Instant capturedAt;

    @Column(name = "reversed_at")
    private Instant reversedAt;

    protected Payment() {
        // Required by JPA.
    }

    public Payment(Long orderId, PaymentPlatform platform, String idempotencyKey, Money amount) {
        this.orderId = Objects.requireNonNull(orderId);
        this.platform = Objects.requireNonNull(platform);
        this.idempotencyKey = Objects.requireNonNull(idempotencyKey);
        this.amountMinor = amount.amountMinor();
        this.currency = amount.currency();
        this.status = PaymentStatus.CREATED;
    }

    public boolean isOpen() {
        return status.isOpen();
    }

    /** True once money was taken, also after refunds. */
    public boolean isCaptured() {
        return capturedAt != null;
    }

    public Money amount() {
        return Money.ofMinor(amountMinor, currency);
    }

    /** What PayPal captured. Only valid when {@link #isCaptured()}. */
    public Money capturedAmount() {
        return Money.ofMinor(capturedAmountMinor, capturedCurrency);
    }

    public void created(String newPaypalOrderId, String newApproveUrl) {
        this.paypalOrderId = Objects.requireNonNull(newPaypalOrderId);
        this.approveUrl = newApproveUrl;
    }

    public void recordPayer(String newPayerId, String newPayerEmail) {
        if (newPayerId != null) {
            this.payerId = newPayerId;
        }
        if (newPayerEmail != null) {
            this.payerEmail = newPayerEmail;
        }
    }

    public void approved() {
        if (status == PaymentStatus.CREATED) {
            this.status = PaymentStatus.APPROVED;
        }
    }

    public void pending(String captureId, String reason) {
        this.status = PaymentStatus.PENDING;
        this.paypalCaptureId = captureId;
        this.failureReason = shorten(reason);
    }

    /**
     * @param forOrder false for a duplicate payment, which never changes the order's status
     */
    public void captured(String captureId, Money captured, boolean forOrder, Instant now) {
        this.status = PaymentStatus.CAPTURED;
        this.paypalCaptureId = Objects.requireNonNull(captureId);
        this.capturedAmountMinor = captured.amountMinor();
        this.capturedCurrency = captured.currency();
        this.capturedAt = now;
        this.settlesOrder = forOrder;
        this.failureReason = null;
    }

    public void fail(String reason) {
        this.status = PaymentStatus.FAILED;
        this.failureReason = shorten(reason);
    }

    public void cancel(String reason) {
        this.status = PaymentStatus.CANCELLED;
        this.failureReason = shorten(reason);
    }

    /**
     * @return true when everything that was captured has now been refunded
     */
    public boolean addRefund(Money refund) {
        Money refunded = Money.ofMinor(refundedAmountMinor, capturedCurrency).plus(refund);
        if (refunded.isGreaterThan(capturedAmount())) {
            throw new IllegalStateException("Refunds of payment " + getPublicId() + " exceed the captured amount");
        }
        this.refundedAmountMinor = refunded.amountMinor();
        boolean full = refunded.equals(capturedAmount());
        this.status = full ? PaymentStatus.REFUNDED : PaymentStatus.PARTIALLY_REFUNDED;
        return full;
    }

    public void reversed(Instant now) {
        this.reversedAt = now;
    }

    private static String shorten(String reason) {
        return reason == null || reason.length() <= MAX_REASON_LENGTH ? reason : reason.substring(0, MAX_REASON_LENGTH);
    }
}
