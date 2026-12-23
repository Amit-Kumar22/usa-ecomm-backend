package com.biharibazaar.api.preorder.repository;

import com.biharibazaar.api.preorder.domain.VariantPreorder;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface VariantPreorderRepository extends JpaRepository<VariantPreorder, Long> {

    @Query("select p from VariantPreorder p where p.enabled = true and p.variantId in :ids")
    List<VariantPreorder> findEnabled(@Param("ids") Collection<Long> variantIds);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from VariantPreorder p where p.variantId = :id")
    Optional<VariantPreorder> findForUpdate(@Param("id") Long variantId);
}
