package com.biharibazaar.api.giftcard.domain;

import com.biharibazaar.api.audit.AuditTrail;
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
 * A gift card. Only the SHA-256 of its code is kept; the code is shown once, when it is issued.
 */
@Getter
@AuditTrail
@Entity
@Table(name = "gift_cards")
public class GiftCard extends BaseEntity {

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "code_hash", nullable = false, updatable = false, length = 64)
    private String codeHash;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "code_last4", nullable = false, updatable = false, length = 4)
    private String codeLast4;

    @Column(name = "amount_minor", nullable = false, updatable = false)
    private long amountMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency", nullable = false, updatable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private GiftCardStatus status;

    @Column(name = "source", nullable = false, updatable = false, length = 16)
    private String source;

    @Column(name = "purchase_id", updatable = false)
    private Long purchaseId;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "recipient_email", length = 254)
    private String recipientEmail;

    @Column(name = "recipient_name", length = 80)
    private String recipientName;

    @Column(name = "sender_name", length = 80)
    private String senderName;

    @Column(name = "message", length = 500)
    private String message;

    @Column(name = "note", length = 300)
    private String note;

    @Column(name = "redeemed_by_user_id")
    private Long redeemedByUserId;

    @Column(name = "redeemed_at")
    private Instant redeemedAt;

    @Column(name = "disabled_reason", length = 300)
    private String disabledReason;

    protected GiftCard() {
    }

    public GiftCard(String codeHash, String codeLast4, long amountMinor, String currency, String source, Long purchaseId,
                    Instant expiresAt, Recipient recipient, String note) {
        this.codeHash = Objects.requireNonNull(codeHash);
        this.codeLast4 = Objects.requireNonNull(codeLast4);
        this.amountMinor = amountMinor;
        this.currency = currency;
        this.source = source;
        this.purchaseId = purchaseId;
        this.expiresAt = expiresAt;
        this.recipientEmail = recipient.email();
        this.recipientName = recipient.name();
        this.senderName = recipient.senderName();
        this.message = recipient.message();
        this.note = note;
        this.status = GiftCardStatus.ACTIVE;
    }

    public boolean isExpired(Instant now) {
        return expiresAt != null && !expiresAt.isAfter(now);
    }

    public void redeem(Long userId, Instant now) {
        this.status = GiftCardStatus.REDEEMED;
        this.redeemedByUserId = userId;
        this.redeemedAt = now;
    }

    public void disable(String reason) {
        this.status = GiftCardStatus.DISABLED;
        this.disabledReason = reason;
    }

    public record Recipient(String email, String name, String senderName, String message) {
    }
}
