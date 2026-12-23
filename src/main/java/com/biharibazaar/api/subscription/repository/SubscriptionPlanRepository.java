package com.biharibazaar.api.subscription.repository;

import com.biharibazaar.api.subscription.domain.SubscriptionPlan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SubscriptionPlanRepository extends JpaRepository<SubscriptionPlan, Long> {

    Optional<SubscriptionPlan> findByPublicId(String publicId);

    Optional<SubscriptionPlan> findBySlug(String slug);

    boolean existsBySlug(String slug);

    List<SubscriptionPlan> findByActiveTrueOrderByNameAsc();

    List<SubscriptionPlan> findAllByOrderByNameAsc();
}
