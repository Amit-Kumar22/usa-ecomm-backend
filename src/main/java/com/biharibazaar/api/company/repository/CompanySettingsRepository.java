package com.biharibazaar.api.company.repository;

import com.biharibazaar.api.company.domain.CompanySettings;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CompanySettingsRepository extends JpaRepository<CompanySettings, Long> {

    Optional<CompanySettings> findBySingleton(int singleton);
}
