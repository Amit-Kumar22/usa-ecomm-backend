package com.biharibazaar.api.shipping.service;

import com.biharibazaar.api.order.dto.OrderShipmentResponse;
import com.biharibazaar.api.order.service.OrderShipments;
import com.biharibazaar.api.shipping.repository.ShipmentEventRepository;
import com.biharibazaar.api.shipping.repository.ShipmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
@RequiredArgsConstructor
public class OrderShipmentsImpl implements OrderShipments {

    private final ShipmentRepository shipmentRepository;
    private final ShipmentEventRepository eventRepository;

    @Override
    @Transactional(readOnly = true)
    public List<OrderShipmentResponse> forOrder(Long orderId) {
        return shipmentRepository.findByOrderIdOrderByIdAsc(orderId).stream()
                .map(s -> new OrderShipmentResponse(s.getPublicId(), s.getKind(), s.getStatus(), s.getCarrier(),
                        s.getTrackingNumber(), s.getTrackingUrl(), s.getShippedAt(), s.getDeliveredAt(),
                        eventRepository.findByShipmentIdOrderByOccurredAtAscIdAsc(s.getId()).stream()
                                .map(e -> new OrderShipmentResponse.Event(e.getStatus(), e.getDescription(), e.getLocation(),
                                        e.getOccurredAt()))
                                .toList()))
                .toList();
    }
}
