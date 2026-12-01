package com.biharibazaar.api.order.domain;

import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;

import java.util.Objects;

/**
 * A note by staff. Never shown to customers.
 */
@Getter
@Entity
@Table(name = "order_notes")
public class OrderNote extends BaseEntity {

    @Column(name = "order_id", nullable = false, updatable = false)
    private Long orderId;

    @Column(name = "author_id", nullable = false, length = 64, updatable = false)
    private String authorId;

    @Column(name = "note", nullable = false, length = 2000, updatable = false)
    private String note;

    protected OrderNote() {
        // Required by JPA.
    }

    public OrderNote(Long orderId, String authorId, String note) {
        this.orderId = Objects.requireNonNull(orderId);
        this.authorId = Objects.requireNonNull(authorId);
        this.note = Objects.requireNonNull(note);
    }
}
