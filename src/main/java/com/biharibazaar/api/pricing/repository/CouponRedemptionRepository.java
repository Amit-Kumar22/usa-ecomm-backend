package com.biharibazaar.api.pricing.repository;

import com.biharibazaar.api.pricing.domain.CouponRedemption;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CouponRedemptionRepository extends JpaRepository<CouponRedemption, Long> {

    long countByCouponIdAndReleasedAtIsNull(Long couponId);

    long countByCouponIdAndUserIdAndReleasedAtIsNull(Long couponId, Long userId);

    Optional<CouponRedemption> findByOrderId(Long orderId);
}
