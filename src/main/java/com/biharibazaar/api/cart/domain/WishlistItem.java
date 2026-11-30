package com.biharibazaar.api.cart.domain;

import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;

import java.time.Instant;

/**
 * A product saved for later. Removing it soft-deletes the row; adding it again revives the same row.
 */
@Getter
@Entity
@Table(name = "wishlist_items")
public class WishlistItem extends BaseEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(name = "product_id", nullable = false, updatable = false)
    private Long productId;

    @Column(name = "added_at", nullable = false)
    private Instant addedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected WishlistItem() {
        // Required by JPA; rows are created by WishlistRepository.add.
    }
}
