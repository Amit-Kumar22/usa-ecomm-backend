package com.biharibazaar.api.order.domain;

import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Objects;

/**
 * One entry of an order's history. Entries are only ever added.
 */
@Getter
@Entity
@Immutable
@Table(name = "order_status_history")
public class OrderStatusChange extends BaseEntity {

    private static final int MAX_NOTE_LENGTH = 500;

    @Column(name = "order_id", nullable = false, updatable = false)
    private Long orderId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "from_status", length = 24, updatable = false)
    private OrderStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "to_status", nullable = false, length = 24, updatable = false)
    private OrderStatus toStatus;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "actor_type", nullable = false, length = 16, updatable = false)
    private OrderActor.Type actorType;

    @Column(name = "actor_id", length = 64, updatable = false)
    private String actorId;

    @Column(name = "note", length = MAX_NOTE_LENGTH, updatable = false)
    private String note;

    @Column(name = "override", nullable = false, updatable = false)
    private boolean override;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    protected OrderStatusChange() {
        // Required by JPA.
    }

    OrderStatusChange(CustomerOrder order, OrderStatus fromStatus, OrderActor actor, String note, boolean override,
                      Instant occurredAt) {
        this.orderId = Objects.requireNonNull(order.getId());
        this.fromStatus = fromStatus;
        this.toStatus = order.getStatus();
        this.actorType = actor.type();
        this.actorId = actor.id();
        this.note = note == null || note.length() <= MAX_NOTE_LENGTH ? note : note.substring(0, MAX_NOTE_LENGTH);
        this.override = override;
        this.occurredAt = occurredAt;
    }
}
