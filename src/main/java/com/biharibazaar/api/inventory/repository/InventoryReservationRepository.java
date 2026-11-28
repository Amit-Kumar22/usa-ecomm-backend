package com.biharibazaar.api.inventory.repository;

import com.biharibazaar.api.inventory.domain.InventoryReservation;
import com.biharibazaar.api.inventory.domain.ReservationStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface InventoryReservationRepository extends JpaRepository<InventoryReservation, Long> {

    List<InventoryReservation> findByOrderReferenceAndStatusInOrderByIdAsc(String orderReference,
                                                                         Collection<ReservationStatus> statuses);

    @Query("""
            select distinct r.orderReference from InventoryReservation r
            where r.status = com.biharibazaar.api.inventory.domain.ReservationStatus.ACTIVE and r.expiresAt <= :now""")
    List<String> findExpiredOrderReferences(@Param("now") Instant now, Pageable pageable);
}
