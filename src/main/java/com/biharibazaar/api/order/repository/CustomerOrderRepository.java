package com.biharibazaar.api.order.repository;

import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.domain.OrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface CustomerOrderRepository extends JpaRepository<CustomerOrder, Long> {

    Optional<CustomerOrder> findByPublicIdAndUserId(String publicId, Long userId);

    Optional<CustomerOrder> findByPublicId(String publicId);

    /** Only the id, so that the order is first loaded under its lock. */
    @Query("select o.id from CustomerOrder o where o.publicId = :publicId")
    Optional<Long> findIdByPublicId(@Param("publicId") String publicId);

    boolean existsByUserIdAndStatusNot(Long userId, OrderStatus status);

    long countByUserIdAndStatus(Long userId, OrderStatus status);

    @Query("""
            select o.id as id, o.userId as userId from CustomerOrder o
            where o.status = com.biharibazaar.api.order.domain.OrderStatus.PENDING_PAYMENT and o.paymentExpiresAt <= :now
              and o.captureToken is null
            order by o.paymentExpiresAt""")
    List<DueOrder> findDue(@Param("now") Instant now, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from CustomerOrder o where o.id = :id")
    Optional<CustomerOrder> findByIdForUpdate(@Param("id") Long id);

    interface DueOrder {

        Long getId();

        Long getUserId();
    }
}
