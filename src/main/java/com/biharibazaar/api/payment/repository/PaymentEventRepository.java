package com.biharibazaar.api.payment.repository;

import com.biharibazaar.api.payment.domain.PaymentEvent;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface PaymentEventRepository extends JpaRepository<PaymentEvent, Long> {

    boolean existsByPaypalEventId(String paypalEventId);

    @Query("select e.id from PaymentEvent e where e.nextAttemptAt <= :now order by e.id")
    List<Long> findDueIds(@Param("now") Instant now, Pageable pageable);
}
