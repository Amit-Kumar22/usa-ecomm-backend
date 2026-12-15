package com.biharibazaar.api.inventory.repository;

import com.biharibazaar.api.inventory.domain.StockBatch;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface StockBatchRepository extends JpaRepository<StockBatch, Long>, JpaSpecificationExecutor<StockBatch> {

    String LOCK_TIMEOUT_MS = "5000";

    /**
     * Sellable batches of a variant in FEFO order (earliest expiry first, batches without an expiry date
     * last and oldest first), locked FOR UPDATE so concurrent reservations of the same variant are
     * serialised and can never oversell.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = LOCK_TIMEOUT_MS))
    @Query("""
            select b from StockBatch b join fetch b.warehouse w
            where b.variantId = :variantId and b.status = com.biharibazaar.api.inventory.domain.BatchStatus.ACTIVE
              and b.qcStatus = com.biharibazaar.api.inventory.domain.QcStatus.PASSED
              and (b.expiryDate is null or b.expiryDate >= :cutoff) and w.active = true
            order by b.expiryDate asc nulls last, b.id asc""")
    List<StockBatch> findSellableForUpdate(@Param("variantId") Long variantId, @Param("cutoff") LocalDate cutoff);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = LOCK_TIMEOUT_MS))
    @Query("select b from StockBatch b join fetch b.warehouse where b.publicId = :publicId")
    Optional<StockBatch> findByPublicIdForUpdate(@Param("publicId") String publicId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = LOCK_TIMEOUT_MS))
    @Query("select b from StockBatch b join fetch b.warehouse where b.id in :ids order by b.id")
    List<StockBatch> findAllByIdForUpdate(@Param("ids") Collection<Long> ids);

    @Query("select b from StockBatch b join fetch b.warehouse where b.publicId = :publicId")
    Optional<StockBatch> findByPublicId(@Param("publicId") String publicId);

    boolean existsByWarehouseIdAndVariantIdAndBatchNo(Long warehouseId, Long variantId, String batchNo);

    @Query("""
            select b from StockBatch b join fetch b.warehouse
            where b.variantId = :variantId and (:warehouseId is null or b.warehouse.id = :warehouseId)
            order by b.expiryDate asc nulls last, b.id asc""")
    List<StockBatch> findByVariant(@Param("variantId") Long variantId, @Param("warehouseId") Long warehouseId);

    /**
     * Sellable quantity per variant: sum of free stock over sellable batches.
     */
    @Query("""
            select b.variantId as variantId, sum(b.qtyAvailable - b.qtyReserved) as sellable
            from StockBatch b
            where b.variantId in :variantIds and b.status = com.biharibazaar.api.inventory.domain.BatchStatus.ACTIVE
              and b.qcStatus = com.biharibazaar.api.inventory.domain.QcStatus.PASSED
              and (b.expiryDate is null or b.expiryDate >= :cutoff) and b.warehouse.active = true
            group by b.variantId""")
    List<VariantSellable> sellableByVariant(@Param("variantIds") Collection<Long> variantIds,
                                            @Param("cutoff") LocalDate cutoff);

    @Query("""
            select b from StockBatch b join fetch b.warehouse
            where b.status = com.biharibazaar.api.inventory.domain.BatchStatus.ACTIVE and b.qtyAvailable > 0
              and b.qcStatus <> com.biharibazaar.api.inventory.domain.QcStatus.FAILED and b.expiryDate <= :until
            order by b.expiryDate asc, b.id asc""")
    Page<StockBatch> findNearExpiry(@Param("until") LocalDate until, Pageable pageable);

    @Query("""
            select b.id from StockBatch b
            where b.status = com.biharibazaar.api.inventory.domain.BatchStatus.ACTIVE and b.expiryDate < :today
            order by b.id""")
    List<Long> findIdsToExpire(@Param("today") LocalDate today, Pageable pageable);

    interface VariantSellable {
        Long getVariantId();

        Long getSellable();
    }
}
