package com.biharibazaar.api.shipping.repository;

import com.biharibazaar.api.shipping.domain.ServiceLevel;
import com.biharibazaar.api.shipping.domain.ShippingRate;
import com.biharibazaar.api.shipping.domain.ShippingZone;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ShippingRateRepository extends JpaRepository<ShippingRate, Long> {

    @Query("""
            select r from ShippingRate r join fetch r.zone z
            where z.active = true and :stateCode member of z.states and r.upToWeightG >= :weightG
            order by r.upToWeightG""")
    List<ShippingRate> findCovering(@Param("stateCode") String stateCode, @Param("weightG") int weightG);

    List<ShippingRate> findByZoneOrderByServiceLevelAscUpToWeightGAsc(ShippingZone zone);

    @Modifying(flushAutomatically = true)
    @Query("delete from ShippingRate r where r.zone = :zone and r.serviceLevel = :level")
    void deleteSlabs(@Param("zone") ShippingZone zone, @Param("level") ServiceLevel level);

    boolean existsByZone(ShippingZone zone);
}
