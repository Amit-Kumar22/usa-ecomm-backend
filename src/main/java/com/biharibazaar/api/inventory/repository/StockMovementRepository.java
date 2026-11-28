package com.biharibazaar.api.inventory.repository;

import com.biharibazaar.api.inventory.domain.ReferenceType;
import com.biharibazaar.api.inventory.domain.StockMovement;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.repository.Repository;

import java.util.List;

/**
 * Insert-and-read access to the append-only stock ledger. Deliberately neither a JpaRepository nor a
 * JpaSpecificationExecutor (which has {@code delete(Specification)}): only the methods declared here
 * exist, and none of them update or delete.
 */
public interface StockMovementRepository extends Repository<StockMovement, Long> {

    StockMovement save(StockMovement movement);

    Page<StockMovement> findAll(Specification<StockMovement> specification, Pageable pageable);

    List<StockMovement> findByBatchIdOrderByIdAsc(Long batchId);

    List<StockMovement> findByReferenceTypeAndReferenceIdOrderByIdAsc(ReferenceType referenceType, String referenceId);
}
