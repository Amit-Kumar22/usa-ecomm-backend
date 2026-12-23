package com.biharibazaar.api.pricealert.repository;

import com.biharibazaar.api.pricealert.domain.PriceAlert;
import com.biharibazaar.api.pricealert.domain.PriceAlertStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PriceAlertRepository extends JpaRepository<PriceAlert, Long> {

    Optional<PriceAlert> findByUserIdAndVariantId(Long userId, Long variantId);

    Optional<PriceAlert> findByPublicIdAndUserId(String publicId, Long userId);

    long countByUserIdAndStatus(Long userId, PriceAlertStatus status);

    Page<PriceAlert> findByUserIdAndStatusInOrderByIdDesc(Long userId, Collection<PriceAlertStatus> statuses,
                                                         Pageable pageable);

    /** Active alerts whose variant now costs less than when they were set. */
    @Query(value = """
            SELECT a.id FROM price_alerts a JOIN product_variants v ON v.id = a.variant_id
            WHERE a.status = 'ACTIVE' AND v.deleted_at IS NULL AND v.active = TRUE
              AND v.price_amount_minor < a.reference_price_minor
              AND (a.target_price_minor IS NULL OR v.price_amount_minor <= a.target_price_minor)
            ORDER BY a.id LIMIT :limit""", nativeQuery = true)
    List<Long> findTriggered(@Param("limit") int limit);
}
