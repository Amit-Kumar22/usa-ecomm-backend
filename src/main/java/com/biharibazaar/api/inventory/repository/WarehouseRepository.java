package com.biharibazaar.api.inventory.repository;

import com.biharibazaar.api.inventory.domain.Warehouse;
import com.biharibazaar.api.inventory.domain.WarehouseType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface WarehouseRepository extends JpaRepository<Warehouse, Long> {

    Optional<Warehouse> findByCode(String code);

    Optional<Warehouse> findByPublicId(String publicId);

    List<Warehouse> findByTypeAndActiveTrueOrderByIdAsc(WarehouseType type);

    List<Warehouse> findAllByOrderByCodeAsc();

    boolean existsByCode(String code);
}
