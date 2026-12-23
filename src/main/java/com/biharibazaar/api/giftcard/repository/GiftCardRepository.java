package com.biharibazaar.api.giftcard.repository;

import com.biharibazaar.api.giftcard.domain.GiftCard;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface GiftCardRepository extends JpaRepository<GiftCard, Long>, JpaSpecificationExecutor<GiftCard> {

    Optional<GiftCard> findByPublicId(String publicId);

    Optional<GiftCard> findByCodeHash(String codeHash);

    Optional<GiftCard> findByPurchaseId(Long purchaseId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from GiftCard c where c.codeHash = :hash")
    Optional<GiftCard> findByCodeHashForUpdate(@Param("hash") String hash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from GiftCard c where c.id = :id")
    Optional<GiftCard> findByIdForUpdate(@Param("id") Long id);
}
