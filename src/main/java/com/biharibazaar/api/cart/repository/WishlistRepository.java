package com.biharibazaar.api.cart.repository;

import com.biharibazaar.api.cart.domain.WishlistItem;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

public interface WishlistRepository extends JpaRepository<WishlistItem, Long> {

    @Query("""
            select w from WishlistItem w
            where w.userId = :userId and w.deletedAt is null
              and exists (select 1 from Product p where p.id = w.productId and p.deletedAt is null)
            order by w.addedAt desc, w.id desc""")
    Page<WishlistItem> findLive(@Param("userId") Long userId, Pageable pageable);

    boolean existsByUserIdAndProductIdAndDeletedAtIsNull(Long userId, Long productId);

    long countByUserIdAndDeletedAtIsNull(Long userId);

    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO wishlist_items (public_id, user_id, product_id, added_at, created_at, updated_at,
                                        created_by, updated_by, version)
            VALUES (:publicId, :userId, :productId, :now, :now, :now, :actor, :actor, 0)
            ON DUPLICATE KEY UPDATE added_at = IF(deleted_at IS NULL, added_at, :now), deleted_at = NULL,
                                    updated_at = :now, updated_by = :actor, version = version + 1""")
    void add(@Param("publicId") String publicId, @Param("userId") Long userId, @Param("productId") Long productId,
             @Param("now") Instant now, @Param("actor") String actor);

    @Modifying
    @Query("""
            update WishlistItem w set w.deletedAt = :now, w.updatedAt = :now, w.version = w.version + 1
            where w.userId = :userId and w.deletedAt is null
              and w.productId in (select p.id from Product p where p.publicId = :productPublicId)""")
    void remove(@Param("userId") Long userId, @Param("productPublicId") String productPublicId, @Param("now") Instant now);

    @Modifying
    @Query("""
            update WishlistItem w set w.deletedAt = :now, w.updatedAt = :now, w.version = w.version + 1
            where w.userId = :userId and w.deletedAt is null""")
    void removeAll(@Param("userId") Long userId, @Param("now") Instant now);
}
