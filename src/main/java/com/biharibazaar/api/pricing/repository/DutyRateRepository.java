package com.biharibazaar.api.pricing.repository;

import com.biharibazaar.api.pricing.domain.DutyRate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DutyRateRepository extends JpaRepository<DutyRate, Long> {

    List<DutyRate> findByHsCodeIn(Collection<String> hsCodes);

    List<DutyRate> findAllByOrderByHsCodeAsc();

    Optional<DutyRate> findByPublicId(String publicId);

    Optional<DutyRate> findByHsCode(String hsCode);
}
