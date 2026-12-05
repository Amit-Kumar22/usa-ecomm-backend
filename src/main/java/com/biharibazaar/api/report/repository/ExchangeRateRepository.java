package com.biharibazaar.api.report.repository;

import com.biharibazaar.api.report.domain.ExchangeRate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ExchangeRateRepository extends JpaRepository<ExchangeRate, Long> {

    Optional<ExchangeRate> findByPublicId(String publicId);

    Optional<ExchangeRate> findByEffectiveDate(LocalDate effectiveDate);

    Page<ExchangeRate> findAllByOrderByEffectiveDateDesc(Pageable pageable);

    List<ExchangeRate> findAllByOrderByEffectiveDateAsc();
}
