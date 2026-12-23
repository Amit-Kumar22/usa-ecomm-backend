package com.biharibazaar.api.subscription.repository;

import com.biharibazaar.api.subscription.domain.SubscriptionBox;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SubscriptionBoxRepository extends JpaRepository<SubscriptionBox, Long> {

    List<SubscriptionBox> findTop6BySubscriptionIdOrderByBoxNumberDesc(Long subscriptionId);

    Optional<SubscriptionBox> findByCouponId(Long couponId);
}
