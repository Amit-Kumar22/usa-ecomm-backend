package com.biharibazaar.api.pricing.repository;

import com.biharibazaar.api.pricing.domain.CustomsFeeSetting;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CustomsFeeSettingRepository extends JpaRepository<CustomsFeeSetting, Long> {

    Optional<CustomsFeeSetting> findBySingleton(int singleton);
}
