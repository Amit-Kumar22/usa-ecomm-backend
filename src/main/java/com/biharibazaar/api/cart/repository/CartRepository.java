package com.biharibazaar.api.cart.repository;

import com.biharibazaar.api.cart.domain.Cart;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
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

    /**
     * Items go with their cart (ON DELETE CASCADE).
     */
    @Modifying
    @Query(nativeQuery = true, value = "DELETE FROM carts WHERE user_id IS NULL AND last_activity_at < :cutoff LIMIT :batch")
    int deleteIdleGuestCarts(@Param("cutoff") Instant cutoff, @Param("batch") int batch);
}
