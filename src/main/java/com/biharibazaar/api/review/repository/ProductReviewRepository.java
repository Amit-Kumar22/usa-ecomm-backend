package com.biharibazaar.api.review.repository;

import com.biharibazaar.api.review.domain.ProductReview;
import com.biharibazaar.api.review.domain.ReviewStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProductReviewRepository extends JpaRepository<ProductReview, Long>, JpaSpecificationExecutor<ProductReview> {

    Optional<ProductReview> findByPublicId(String publicId);

    Optional<ProductReview> findByProductIdAndUserId(Long productId, Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ProductReview r where r.id = :id")
    Optional<ProductReview> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ProductReview r where r.productId = :productId and r.userId = :userId")
    Optional<ProductReview> findByProductIdAndUserIdForUpdate(@Param("productId") Long productId, @Param("userId") Long userId);

    Page<ProductReview> findByUserIdAndDeletedAtIsNullOrderByIdDesc(Long userId, Pageable pageable);

    List<ProductReview> findByUserIdAndDeletedAtIsNull(Long userId);

    long countByProductIdAndStatusAndDeletedAtIsNull(Long productId, ReviewStatus status);

    /**
     * The customer's latest delivered order that contains the product, which makes them a verified buyer.
     */
    @Query(nativeQuery = true, value = """
            SELECT o.id FROM orders o JOIN order_items i ON i.order_id = o.id
            WHERE o.user_id = :userId AND o.status = 'DELIVERED' AND i.product_public_id = :productPublicId
            ORDER BY o.id DESC LIMIT 1""")
    Optional<Long> findDeliveredOrderId(@Param("userId") Long userId, @Param("productPublicId") String productPublicId);

    /**
     * Products in the customer's delivered orders, most recently ordered first.
     */
    @Query(nativeQuery = true, value = """
            SELECT i.product_public_id FROM orders o JOIN order_items i ON i.order_id = o.id
            WHERE o.user_id = :userId AND o.status = 'DELIVERED'
            GROUP BY i.product_public_id ORDER BY MAX(o.id) DESC LIMIT :limit""")
    List<String> findDeliveredProductIds(@Param("userId") Long userId, @Param("limit") int limit);
}
