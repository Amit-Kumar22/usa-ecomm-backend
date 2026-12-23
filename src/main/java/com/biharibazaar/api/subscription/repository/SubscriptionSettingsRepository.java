package com.biharibazaar.api.subscription.repository;

import com.biharibazaar.api.subscription.domain.SubscriptionSettings;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SubscriptionSettingsRepository extends JpaRepository<SubscriptionSettings, Long> {
}
