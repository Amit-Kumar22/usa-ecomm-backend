package com.biharibazaar.api.catalog.repository;

import com.biharibazaar.api.catalog.domain.Category;
import com.biharibazaar.api.catalog.domain.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {

    Optional<Product> findByPublicIdAndDeletedAtIsNull(String publicId);

    @Query("select p from Product p join fetch p.category where p.slug = :slug and p.deletedAt is null")
    Optional<Product> findLiveBySlug(@Param("slug") String slug);

    boolean existsBySlug(String slug);

    boolean existsByCategoryAndDeletedAtIsNull(Category category);

    @Query("select distinct p from Product p join fetch p.category where p.id in :ids")
    List<Product> findAllWithCategoryByIdIn(@Param("ids") Collection<Long> ids);

    List<Product> findByPublicIdInAndDeletedAtIsNull(Collection<String> publicIds);

    @Query("select p from Product p where p.deletedAt is null order by p.id")
    List<Product> findAllLiveOrderById();
}
