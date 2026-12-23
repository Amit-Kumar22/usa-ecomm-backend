package com.biharibazaar.api.rewards.repository;

import com.biharibazaar.api.rewards.domain.RewardsSettings;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RewardsSettingsRepository extends JpaRepository<RewardsSettings, Long> {
}
