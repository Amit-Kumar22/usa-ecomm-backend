package com.biharibazaar.api.giftcard.repository;

import com.biharibazaar.api.giftcard.domain.GiftCardPurchase;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface GiftCardPurchaseRepository extends JpaRepository<GiftCardPurchase, Long> {

    Optional<GiftCardPurchase> findByPublicId(String publicId);

    Optional<GiftCardPurchase> findByPaypalOrderId(String paypalOrderId);

    Optional<GiftCardPurchase> findByPaypalCaptureId(String captureId);

    Page<GiftCardPurchase> findByBuyerUserIdOrderByIdDesc(Long buyerUserId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from GiftCardPurchase p where p.id = :id")
    Optional<GiftCardPurchase> findByIdForUpdate(@Param("id") Long id);
}
