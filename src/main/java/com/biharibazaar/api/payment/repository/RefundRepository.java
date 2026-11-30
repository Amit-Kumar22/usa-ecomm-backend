package com.biharibazaar.api.payment.repository;

import com.biharibazaar.api.payment.domain.Payment;
import com.biharibazaar.api.payment.domain.Refund;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface RefundRepository extends JpaRepository<Refund, Long> {

    @Query("select r.payment.id from Refund r where r.id = :id")
    Optional<Long> findPaymentId(@Param("id") Long id);

    Optional<Refund> findByOrderIdAndIdempotencyKey(Long orderId, String idempotencyKey);

    List<Refund> findByPaymentOrderByIdAsc(Payment payment);

    List<Refund> findByPaymentInOrderByIdAsc(Collection<Payment> payments);

    @Query("""
            select r.id from Refund r
            where r.status = com.biharibazaar.api.payment.domain.RefundStatus.PENDING
              and r.createdAt <= :createdBefore and r.id > :afterId
            order by r.id""")
    List<Long> findPendingIds(@Param("createdBefore") Instant createdBefore, @Param("afterId") Long afterId,
                              Pageable pageable);
}
