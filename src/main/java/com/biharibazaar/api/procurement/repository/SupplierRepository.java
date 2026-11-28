package com.biharibazaar.api.procurement.repository;

import com.biharibazaar.api.procurement.domain.Supplier;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface SupplierRepository extends JpaRepository<Supplier, Long>, JpaSpecificationExecutor<Supplier> {

    Optional<Supplier> findByPublicIdAndDeletedAtIsNull(String publicId);

    boolean existsByCode(String code);
}
