package com.biharibazaar.api.catalog.repository;

import com.biharibazaar.api.catalog.domain.ProductVariant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductVariantRepository extends JpaRepository<ProductVariant, Long> {

    @Query("select v from ProductVariant v join fetch v.product where v.publicId = :publicId and v.deletedAt is null")
    Optional<ProductVariant> findLiveByPublicId(@Param("publicId") String publicId);

    Optional<ProductVariant> findBySku(String sku);

    boolean existsBySku(String sku);

    Optional<ProductVariant> findByBarcode(String barcode);

    @Query("select v from ProductVariant v join fetch v.product where v.id in :ids")
    List<ProductVariant> findAllWithProductByIdIn(@Param("ids") Collection<Long> ids);

    @Query("select v from ProductVariant v join fetch v.product where v.publicId in :publicIds and v.deletedAt is null")
    List<ProductVariant> findLiveWithProductByPublicIdIn(@Param("publicIds") Collection<String> publicIds);
}
