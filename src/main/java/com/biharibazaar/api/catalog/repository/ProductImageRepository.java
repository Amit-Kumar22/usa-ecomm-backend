package com.biharibazaar.api.catalog.repository;

import com.biharibazaar.api.catalog.domain.ProductImage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ProductImageRepository extends JpaRepository<ProductImage, Long> {

    @Query("select i from ProductImage i join fetch i.product where i.publicId = :publicId and i.deletedAt is null")
    Optional<ProductImage> findLiveByPublicId(@Param("publicId") String publicId);
}
