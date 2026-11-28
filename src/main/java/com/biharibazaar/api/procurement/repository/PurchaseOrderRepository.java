package com.biharibazaar.api.procurement.repository;

import com.biharibazaar.api.procurement.domain.PurchaseOrder;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, Long>, JpaSpecificationExecutor<PurchaseOrder> {

    Optional<PurchaseOrder> findByPublicId(String publicId);

    /**
     * Locks the order so two goods receipts against it cannot over-receive in parallel.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select po from PurchaseOrder po where po.publicId = :publicId")
    Optional<PurchaseOrder> findByPublicIdForUpdate(@Param("publicId") String publicId);
}
