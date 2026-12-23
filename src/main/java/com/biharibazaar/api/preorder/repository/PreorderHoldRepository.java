package com.biharibazaar.api.preorder.repository;

import com.biharibazaar.api.preorder.domain.PreorderHold;
import com.biharibazaar.api.preorder.domain.PreorderHoldStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface PreorderHoldRepository extends JpaRepository<PreorderHold, Long> {

    List<PreorderHold> findByOrderReference(String orderReference);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select h from PreorderHold h where h.orderReference = :ref order by h.id")
    List<PreorderHold> findByOrderReferenceForUpdate(@Param("ref") String orderReference);

    /** Units that count against the pre-order limit: not released. */
    @Query("""
            select h.variantId as variantId, sum(h.quantity) as quantity from PreorderHold h
            where h.variantId in :ids and h.status <> com.biharibazaar.api.preorder.domain.PreorderHoldStatus.RELEASED
            group by h.variantId""")
    List<VariantQuantity> soldByVariant(@Param("ids") Collection<Long> variantIds);

    @Query("""
            select distinct h.orderReference from PreorderHold h where h.status = :status
            order by h.orderReference""")
    List<String> referencesWithStatus(@Param("status") PreorderHoldStatus status, Pageable page);

    @Query("select h from PreorderHold h where h.status = :status order by h.id")
    List<PreorderHold> findByStatus(@Param("status") PreorderHoldStatus status, Pageable page);

    interface VariantQuantity {
        Long getVariantId();

        Long getQuantity();
    }
}
