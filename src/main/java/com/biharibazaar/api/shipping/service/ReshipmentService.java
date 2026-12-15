package com.biharibazaar.api.shipping.service;

import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.inventory.service.InventoryReservationService;
import com.biharibazaar.api.inventory.service.ReservationLine;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.domain.OrderItem;
import com.biharibazaar.api.shipping.domain.Shipment;
import com.biharibazaar.api.shipping.domain.ShipmentKind;
import com.biharibazaar.api.shipping.repository.ShipmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Creates replacement parcels. The caller holds the order's lock in its own transaction.
 */
@Component
@RequiredArgsConstructor
public class ReshipmentService {

    private final ShipmentRepository shipmentRepository;
    private final InventoryReservationService reservations;

    /**
     * Sends the same items again.
     *
     * @return the new shipment's id
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Long create(CustomerOrder order, Map<OrderItem, Integer> quantities) {
        return create(order, quantities.entrySet().stream()
                .map(entry -> new Shipment.ReshipLine(entry.getKey(), entry.getValue(), null)).toList());
    }

    /**
     * Sends the given lines, some of them perhaps in another size.
     *
     * @return the new shipment's id
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Long create(CustomerOrder order, List<Shipment.ReshipLine> lines) {
        if (!order.getStatus().isHandedOver()) {
            throw new ConflictException(ErrorCode.SHIPMENT_STATE_CONFLICT,
                    "Nothing can be sent again while the order is " + order.getStatus() + ".");
        }
        List<Shipment> shipments = shipmentRepository.findByOrderIdOrderByIdAsc(order.getId());
        if (shipments.stream().anyMatch(shipment -> shipment.getStatus().isOpen())) {
            throw new ConflictException(ErrorCode.SHIPMENT_STATE_CONFLICT,
                    "This order already has a parcel in the warehouse. Ship it first.");
        }
        long number = shipments.stream().filter(shipment -> shipment.getKind() == ShipmentKind.RESHIP).count() + 1;
        String reference = order.getOrderNumber() + "-R" + number;
        Map<Long, Integer> perVariant = new LinkedHashMap<>();
        lines.forEach(line -> perVariant.merge(line.exchange() == null ? line.item().getVariantId()
                : line.exchange().variantId(), line.quantity(), Integer::sum));
        reservations.reserve(reference, perVariant.entrySet().stream()
                .map(entry -> new ReservationLine(entry.getKey(), entry.getValue())).toList());
        reservations.confirm(reference);
        return shipmentRepository.saveAndFlush(Shipment.reship(order, reference, lines)).getId();
    }
}
