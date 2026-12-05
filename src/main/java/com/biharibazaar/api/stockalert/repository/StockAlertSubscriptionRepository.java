package com.biharibazaar.api.stockalert.repository;

import com.biharibazaar.api.stockalert.domain.StockAlertStatus;
import com.biharibazaar.api.stockalert.domain.StockAlertSubscription;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface StockAlertSubscriptionRepository extends JpaRepository<StockAlertSubscription, Long> {

    Optional<StockAlertSubscription> findByUserIdAndVariantId(Long userId, Long variantId);

    Optional<StockAlertSubscription> findByPublicIdAndUserId(String publicId, Long userId);

    Page<StockAlertSubscription> findByUserIdAndStatusInOrderByIdDesc(Long userId, Collection<StockAlertStatus> statuses,
                                                                       Pageable pageable);

    long countByUserIdAndStatus(Long userId, StockAlertStatus status);

    /**
     * A batch of waiting subscribers, locked so a second delivery of the same event skips them.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from StockAlertSubscription s where s.variantId = :variantId and s.status = :status order by s.id")
    List<StockAlertSubscription> findForUpdate(@Param("variantId") Long variantId, @Param("status") StockAlertStatus status,
                                               Pageable pageable);
}
