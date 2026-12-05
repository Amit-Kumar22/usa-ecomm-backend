package com.biharibazaar.api.cart.repository;

import com.biharibazaar.api.cart.domain.Cart;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface CartRepository extends JpaRepository<Cart, Long> {

    Optional<Cart> findByUserId(Long userId);

    Optional<Cart> findByTokenHash(String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Cart c where c.userId = :userId")
    Optional<Cart> findByUserIdForUpdate(@Param("userId") Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Cart c where c.tokenHash = :tokenHash")
    Optional<Cart> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    /**
     * Creates the user's cart unless a concurrent request already did.
     */
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO carts (public_id, user_id, last_activity_at, created_at, updated_at, created_by, updated_by, version)
            VALUES (:publicId, :userId, :now, :now, :now, :actor, :actor, 0)
            ON DUPLICATE KEY UPDATE user_id = user_id""")
    void insertForUserIfAbsent(@Param("publicId") String publicId, @Param("userId") Long userId,
                               @Param("now") Instant now, @Param("actor") String actor);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Cart c where c.id = :id")
    Optional<Cart> findByIdForUpdate(@Param("id") Long id);

    /**
     * Carts of signed-in customers who agreed to marketing email, untouched since between {@code oldest} and
     * {@code newest}, with items, and not yet reminded about their current contents.
     */
    @Query(nativeQuery = true, value = """
            SELECT c.id FROM carts c JOIN users u ON u.id = c.user_id
            WHERE c.user_id IS NOT NULL AND c.last_activity_at BETWEEN :oldest AND :newest
              AND (c.reminded_activity_at IS NULL OR c.reminded_activity_at <> c.last_activity_at)
              AND u.status = 'ACTIVE' AND u.marketing_opt_in = TRUE
              AND EXISTS (SELECT 1 FROM cart_items i WHERE i.cart_id = c.id)
            ORDER BY c.id LIMIT :batch""")
    List<Long> findReminderCandidates(@Param("oldest") Instant oldest, @Param("newest") Instant newest,
                                      @Param("batch") int batch);

    /**
     * Items go with their cart (ON DELETE CASCADE).
     */
    @Modifying
    @Query(nativeQuery = true, value = "DELETE FROM carts WHERE user_id IS NULL AND last_activity_at < :cutoff LIMIT :batch")
    int deleteIdleGuestCarts(@Param("cutoff") Instant cutoff, @Param("batch") int batch);
}
