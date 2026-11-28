package com.biharibazaar.api.inventory.repository;

import com.biharibazaar.api.inventory.domain.AdjustmentStatus;
import com.biharibazaar.api.inventory.domain.StockAdjustment;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface StockAdjustmentRepository extends JpaRepository<StockAdjustment, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from StockAdjustment a where a.publicId = :publicId")
    Optional<StockAdjustment> findByPublicIdForUpdate(@Param("publicId") String publicId);

    @Query(value = "select a from StockAdjustment a join fetch a.batch where (:status is null or a.status = :status)",
            countQuery = "select count(a) from StockAdjustment a where (:status is null or a.status = :status)")
    Page<StockAdjustment> findByStatus(@Param("status") AdjustmentStatus status, Pageable pageable);
}
