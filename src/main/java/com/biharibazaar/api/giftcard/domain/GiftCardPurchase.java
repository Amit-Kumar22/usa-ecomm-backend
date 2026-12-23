package com.biharibazaar.api.giftcard.domain;

import com.biharibazaar.api.common.domain.BaseEntity;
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
 * A customer paying for a gift card with PayPal. The card is issued once the capture completes.
 */
@Getter
@Entity
@Table(name = "gift_card_purchases")
public class GiftCardPurchase extends BaseEntity {

    @Column(name = "buyer_user_id", nullable = false, updatable = false)
    private Long buyerUserId;

    @Column(name = "amount_minor", nullable = false, updatable = false)
    private long amountMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency", nullable = false, updatable = false, length = 3)
    private String currency;

    @Column(name = "recipient_email", nullable = false, length = 254)
    private String recipientEmail;

    @Column(name = "recipient_name", length = 80)
    private String recipientName;

    @Column(name = "sender_name", length = 80)
    private String senderName;

    @Column(name = "message", length = 500)
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private GiftCardPurchaseStatus status;

    @Column(name = "paypal_order_id", length = 64)
    private String paypalOrderId;

    @Column(name = "paypal_capture_id", length = 64)
    private String paypalCaptureId;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "refunded_at")
    private Instant refundedAt;

    protected GiftCardPurchase() {
    }

    public GiftCardPurchase(Long buyerUserId, long amountMinor, String currency, GiftCard.Recipient recipient) {
        this.buyerUserId = Objects.requireNonNull(buyerUserId);
        this.amountMinor = amountMinor;
        this.currency = currency;
        this.recipientEmail = recipient.email();
        this.recipientName = recipient.name();
        this.senderName = recipient.senderName();
        this.message = recipient.message();
        this.status = GiftCardPurchaseStatus.PENDING;
    }

    public void created(String paypalOrderId) {
        this.paypalOrderId = paypalOrderId;
    }

    public void paid(String captureId, Instant now) {
        this.status = GiftCardPurchaseStatus.PAID;
        this.paypalCaptureId = captureId;
        this.paidAt = now;
    }

    public void failed() {
        this.status = GiftCardPurchaseStatus.FAILED;
    }

    public void refunded(Instant now) {
        this.status = GiftCardPurchaseStatus.REFUNDED;
        this.refundedAt = now;
    }

    public GiftCard.Recipient recipient() {
        return new GiftCard.Recipient(recipientEmail, recipientName, senderName, message);
    }
}
