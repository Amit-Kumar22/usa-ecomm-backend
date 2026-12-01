package com.biharibazaar.api.shipping.service;

import com.biharibazaar.api.inventory.service.InventoryReservationService;
import com.biharibazaar.api.notification.NotificationService;
import com.biharibazaar.api.order.domain.OrderStatus;
import com.biharibazaar.api.order.domain.OrderStatusChanged;
import com.biharibazaar.api.order.event.OrderDeliveredEvent;
import com.biharibazaar.api.order.event.OrderShippedEvent;
import com.biharibazaar.api.order.service.CustomerRecipients;
import com.biharibazaar.api.shipping.domain.Shipment;
import com.biharibazaar.api.shipping.domain.ShipmentKind;
import com.biharibazaar.api.shipping.repository.ShipmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Keeps shipments in step with their orders, and emails customers about their parcels.
 */
@Component
@RequiredArgsConstructor
public class ShipmentOrderListener {

    private final ShipmentRepository shipmentRepository;
    private final InventoryReservationService reservations;
    private final CustomerRecipients customerRecipients;
    private final NotificationService notificationService;

    /**
     * A cancelled or refunded order must not be shipped, and a corrected status also applies to the
     * parcel. Runs in the transaction that changes the order, which also releases the original stock.
     */
    @EventListener
    public void onStatusChanged(OrderStatusChanged event) {
        if (event.to().isHandedOver()) {
            shipmentRepository.findByOrderIdOrderByIdAsc(event.order().getId()).stream()
                    .filter(shipment -> shipment.getKind() == ShipmentKind.ORIGINAL && shipment.getStatus().isHandedOver()
                            && shipment.getStatus().orderStatus() != event.to())
                    .forEach(shipment -> shipment.correct(event.to()));
            return;
        }
        if (event.to() != OrderStatus.CANCELLED && event.to() != OrderStatus.REFUNDED) {
            return;
        }
        shipmentRepository.findByOrderIdOrderByIdAsc(event.order().getId()).stream()
                .filter(shipment -> shipment.getStatus().isOpen())
                .forEach(shipment -> {
                    shipment.cancel();
                    if (shipment.getKind() == ShipmentKind.RESHIP) {
                        reservations.release(shipment.getStockReference(), "Order " + event.to());
                    }
                });
    }

    @EventListener
    public void onShipped(OrderShippedEvent event) {
        Shipment shipment = shipmentRepository.findByPublicId(event.shipmentId()).orElseThrow();
        customerRecipients.forOrder(event.orderId()).ifPresent(recipient -> notificationService.sendOrderShipped(recipient,
                event.orderNumber(), shipment.getCarrier(), shipment.getTrackingNumber(), shipment.getTrackingUrl()));
    }

    @EventListener
    public void onDelivered(OrderDeliveredEvent event) {
        customerRecipients.forOrder(event.orderId())
                .ifPresent(recipient -> notificationService.sendOrderDelivered(recipient, event.orderNumber()));
    }
}
