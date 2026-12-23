package com.biharibazaar.api.subscription.repository;

import com.biharibazaar.api.subscription.domain.Subscription;
import com.biharibazaar.api.subscription.domain.SubscriptionStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface SubscriptionRepository extends JpaRepository<Subscription, Long> {

    Optional<Subscription> findByPublicIdAndUserId(String publicId, Long userId);

    List<Subscription> findByUserIdOrderByIdDesc(Long userId);

    long countByUserIdAndStatusNot(Long userId, SubscriptionStatus status);

    Page<Subscription> findByStatusOrderByIdDesc(SubscriptionStatus status, Pageable pageable);

    Page<Subscription> findAllByOrderByIdDesc(Pageable pageable);

    @Query("""
            select s.id from Subscription s where s.status = com.biharibazaar.api.subscription.domain.SubscriptionStatus.ACTIVE
            and s.nextBoxOn <= :today order by s.nextBoxOn, s.id""")
    List<Long> findDueIds(@Param("today") LocalDate today, Pageable page);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Subscription s where s.id = :id")
    Optional<Subscription> findByIdForUpdate(@Param("id") Long id);
}
