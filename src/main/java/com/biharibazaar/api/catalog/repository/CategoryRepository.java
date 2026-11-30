package com.biharibazaar.api.catalog.repository;

import com.biharibazaar.api.catalog.domain.Category;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CategoryRepository extends JpaRepository<Category, Long> {

    Optional<Category> findByPublicIdAndDeletedAtIsNull(String publicId);

    List<Category> findByPublicIdInAndDeletedAtIsNull(Collection<String> publicIds);

    Optional<Category> findBySlugAndDeletedAtIsNull(String slug);

    boolean existsBySlug(String slug);

    @Query("select c from Category c left join fetch c.image where c.deletedAt is null order by c.sortOrder, c.name")
    List<Category> findAllLive();

    boolean existsByParentAndDeletedAtIsNull(Category parent);
}
