package com.biharibazaar.api.rewards.service;

import com.biharibazaar.api.rewards.domain.RewardsSettings;
import com.biharibazaar.api.rewards.repository.RewardsSettingsRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RewardsSettingsProvider {

    private final RewardsSettingsRepository repository;

    public RewardsSettings current() {
        return repository.findById(RewardsSettings.ID).orElseThrow(() ->
                new IllegalStateException("rewards_settings row is missing"));
    }
}
