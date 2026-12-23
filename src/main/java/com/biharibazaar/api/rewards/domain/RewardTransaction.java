package com.biharibazaar.api.rewards.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

/**
 * One change to a balance. Never updated.
 */
@Getter
@Entity
@Table(name = "reward_transactions")
public class RewardTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.CHAR)
    @Column(name = "public_id", nullable = false, updatable = false, length = 36)
    private String publicId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, updatable = false, length = 16)
    private RewardKind kind;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason", nullable = false, updatable = false, length = 32)
    private RewardReason reason;

    @Column(name = "amount", nullable = false, updatable = false)
    private long amount;

    @Column(name = "balance_after", nullable = false, updatable = false)
    private long balanceAfter;

    @Column(name = "order_id", updatable = false)
    private Long orderId;

    @Column(name = "dedup_key", updatable = false, length = 100)
    private String dedupKey;

    @Column(name = "note", updatable = false, length = 300)
    private String note;

    @Column(name = "created_by", updatable = false, length = 64)
    private String createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected RewardTransaction() {
    }

    RewardTransaction(Long userId, RewardKind kind, RewardReason reason, long amount, long balanceAfter, Long orderId,
                      String dedupKey, String note, String createdBy, Instant now) {
        this.publicId = UUID.randomUUID().toString();
        this.userId = userId;
        this.kind = kind;
        this.reason = reason;
        this.amount = amount;
        this.balanceAfter = balanceAfter;
        this.orderId = orderId;
        this.dedupKey = dedupKey;
        this.note = note;
        this.createdBy = createdBy;
        this.createdAt = now;
    }

    /** Builds the change and applies it to the wallet. */
    public static RewardTransaction post(RewardWallet wallet, RewardKind kind, RewardReason reason, long amount,
                                         Long orderId, String dedupKey, String note, String createdBy, Instant now) {
        long balance = wallet.apply(kind, amount, reason.isActivity(), now);
        return new RewardTransaction(wallet.getUserId(), kind, reason, amount, balance, orderId, dedupKey, note,
                createdBy, now);
    }
}
