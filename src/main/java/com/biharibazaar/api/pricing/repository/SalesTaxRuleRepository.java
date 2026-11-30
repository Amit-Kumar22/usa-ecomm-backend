package com.biharibazaar.api.pricing.repository;

import com.biharibazaar.api.pricing.domain.SalesTaxRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SalesTaxRuleRepository extends JpaRepository<SalesTaxRule, Long> {

    Optional<SalesTaxRule> findByStateCode(String stateCode);

    List<SalesTaxRule> findAllByOrderByStateCodeAsc();
}
