package com.biharibazaar.api.shipping.repository;

import com.biharibazaar.api.shipping.domain.ShippingZone;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ShippingZoneRepository extends JpaRepository<ShippingZone, Long> {

    Optional<ShippingZone> findByPublicId(String publicId);

    boolean existsByCode(String code);

    List<ShippingZone> findAllByOrderByCodeAsc();

    @Query("select distinct z from ShippingZone z join z.states s where s in :states")
    List<ShippingZone> findByAnyState(@Param("states") Collection<String> states);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select z from ShippingZone z where z.publicId = :publicId")
    Optional<ShippingZone> findByPublicIdForUpdate(@Param("publicId") String publicId);
}
