package com.biharibazaar.api.shipping.repository;

import com.biharibazaar.api.shipping.domain.ShipmentEvent;
import org.springframework.data.repository.Repository;

import java.util.List;

public interface ShipmentEventRepository extends Repository<ShipmentEvent, Long> {

    ShipmentEvent save(ShipmentEvent event);

    List<ShipmentEvent> findByShipmentIdOrderByOccurredAtAscIdAsc(Long shipmentId);
}
