package com.biharibazaar.api.catalog.repository;

import com.biharibazaar.api.catalog.domain.ProductCollection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProductCollectionRepository extends JpaRepository<ProductCollection, Long> {

    Optional<ProductCollection> findByPublicIdAndDeletedAtIsNull(String publicId);

    Optional<ProductCollection> findBySlugAndActiveTrueAndDeletedAtIsNull(String slug);

    boolean existsBySlug(String slug);

    List<ProductCollection> findByDeletedAtIsNullOrderBySortOrderAscNameAsc();

    List<ProductCollection> findByActiveTrueAndShowOnHomeTrueAndDeletedAtIsNullOrderBySortOrderAscNameAsc();
}
