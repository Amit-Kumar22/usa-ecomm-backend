package com.biharibazaar.api.shipping.service;

import com.biharibazaar.api.catalog.domain.Product;
import com.biharibazaar.api.catalog.repository.ProductRepository;
import com.biharibazaar.api.inventory.service.InventoryReservationService;
import com.biharibazaar.api.notification.NotificationService;
import com.biharibazaar.api.order.domain.OrderStatus;
import com.biharibazaar.api.order.domain.OrderStatusChanged;
import com.biharibazaar.api.order.event.OrderDeliveredEvent;
import com.biharibazaar.api.order.event.OrderOutForDeliveryEvent;
import com.biharibazaar.api.order.event.OrderShippedEvent;
import com.biharibazaar.api.order.service.CustomerRecipients;
import com.biharibazaar.api.shipping.domain.Shipment;
import com.biharibazaar.api.shipping.domain.ShipmentKind;
import com.biharibazaar.api.shipping.repository.ShipmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
    private final ProductRepository productRepository;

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
                ref(event.orderId(), event.orderNumber()), parcel(shipment)));
    }

    @EventListener
    public void onOutForDelivery(OrderOutForDeliveryEvent event) {
        Shipment shipment = shipmentRepository.findByPublicId(event.shipmentId()).orElseThrow();
        customerRecipients.forOrder(event.orderId()).ifPresent(recipient -> notificationService.sendOrderOutForDelivery(
                recipient, ref(event.orderId(), event.orderNumber()), parcel(shipment), event.occurredAt()));
    }

    /**
     * The delivered email asks for a review of each product in the parcel that is still sold.
     */
    @EventListener
    public void onDelivered(OrderDeliveredEvent event) {
        Shipment shipment = shipmentRepository.findByPublicId(event.shipmentId()).orElseThrow();
        Map<String, String> names = new LinkedHashMap<>();
        shipment.getItems().forEach(item -> names.putIfAbsent(item.getOrderItem().getProductPublicId(),
                item.getOrderItem().getProductName()));
        List<NotificationService.ReviewableProduct> products = productRepository
                .findByPublicIdInAndDeletedAtIsNull(names.keySet()).stream()
                .filter(Product::isVisibleOnStorefront)
                .map(product -> new NotificationService.ReviewableProduct(product.getPublicId(), product.getSlug(),
                        names.get(product.getPublicId())))
                .toList();
        customerRecipients.forOrder(event.orderId()).ifPresent(recipient -> notificationService.sendOrderDelivered(
                recipient, ref(event.orderId(), event.orderNumber()), event.shipmentId(), products));
    }

    private static NotificationService.OrderRef ref(String orderId, String orderNumber) {
        return new NotificationService.OrderRef(orderId, orderNumber);
    }

    private static NotificationService.Parcel parcel(Shipment shipment) {
        return new NotificationService.Parcel(shipment.getPublicId(), shipment.getCarrier(), shipment.getTrackingNumber(),
                shipment.getTrackingUrl());
    }
}
