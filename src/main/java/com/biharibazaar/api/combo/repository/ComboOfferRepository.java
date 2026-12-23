package com.biharibazaar.api.combo.repository;

import com.biharibazaar.api.combo.domain.ComboOffer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ComboOfferRepository extends JpaRepository<ComboOffer, Long>, JpaSpecificationExecutor<ComboOffer> {

    @Query("""
            SELECT c FROM ComboOffer c
            WHERE c.active = true AND c.deletedAt IS NULL
              AND (c.validFrom IS NULL OR c.validFrom <= :now) AND (c.validTo IS NULL OR c.validTo > :now)
            ORDER BY c.sortOrder, c.id""")
    List<ComboOffer> findLive(@Param("now") Instant now);

    Optional<ComboOffer> findByPublicIdAndDeletedAtIsNull(String publicId);

    Optional<ComboOffer> findBySlugAndDeletedAtIsNull(String slug);

    boolean existsBySlug(String slug);
}
