package com.biharibazaar.api.returns.repository;

import com.biharibazaar.api.returns.domain.ReturnSettings;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReturnSettingsRepository extends JpaRepository<ReturnSettings, Long> {
}
