package com.biharibazaar.api.catalog.repository;

import com.biharibazaar.api.catalog.domain.Banner;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface BannerRepository extends JpaRepository<Banner, Long> {

    Optional<Banner> findByPublicIdAndDeletedAtIsNull(String publicId);

    List<Banner> findByDeletedAtIsNullOrderByPlacementAscSortOrderAsc();

    @Query("""
            select b from Banner b join fetch b.image
            where b.active = true and b.deletedAt is null
              and (b.startsAt is null or b.startsAt <= :now) and (b.endsAt is null or b.endsAt > :now)
            order by b.placement, b.sortOrder""")
    List<Banner> findLive(@Param("now") Instant now);
}
