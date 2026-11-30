package com.biharibazaar.api.payment.repository;

import com.biharibazaar.api.payment.domain.Payment;
import com.biharibazaar.api.payment.domain.PaymentStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long>, JpaSpecificationExecutor<Payment> {

    /** Only the order id, so that the payment is first loaded under the order's lock. */
    @Query("select p.orderId from Payment p where p.id = :id")
    Optional<Long> findOrderId(@Param("id") Long id);

    @Query("select p.id from Payment p where p.paypalOrderId = :paypalOrderId")
    Optional<Long> findIdByPaypalOrderId(@Param("paypalOrderId") String paypalOrderId);

    @Query("select p.id from Payment p where p.paypalCaptureId = :captureId")
    Optional<Long> findIdByPaypalCaptureId(@Param("captureId") String captureId);

    Optional<Payment> findByOrderIdAndIdempotencyKey(Long orderId, String idempotencyKey);

    Optional<Payment> findByOrderIdAndPaypalOrderId(Long orderId, String paypalOrderId);

    Optional<Payment> findFirstByOrderIdAndSettlesOrderTrue(Long orderId);

    Optional<Payment> findFirstByOrderIdOrderByIdDesc(Long orderId);

    List<Payment> findByOrderIdOrderByIdAsc(Long orderId);

    List<Payment> findByOrderIdAndStatusIn(Long orderId, Collection<PaymentStatus> statuses);

    @Query("""
            select p.id from Payment p
            where p.status in :statuses and p.createdAt <= :createdBefore and p.id > :afterId
            order by p.id""")
    List<Long> findIdsToReconcile(@Param("statuses") Collection<PaymentStatus> statuses,
                                  @Param("createdBefore") Instant createdBefore, @Param("afterId") Long afterId,
                                  Pageable pageable);
}
