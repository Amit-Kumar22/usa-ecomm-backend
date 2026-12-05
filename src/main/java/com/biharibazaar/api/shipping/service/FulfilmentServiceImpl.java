package com.biharibazaar.api.shipping.service;

import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.common.outbox.OutboxPublisher;
import com.biharibazaar.api.common.tx.LockRetryTemplate;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.document.domain.DocumentType;
import com.biharibazaar.api.document.repository.OrderDocumentRepository;
import com.biharibazaar.api.inventory.repository.StockBatchRepository;
import com.biharibazaar.api.inventory.service.InventoryReservationService;
import com.biharibazaar.api.inventory.service.ReservationLine;
import com.biharibazaar.api.inventory.service.ReservationResult;
import com.biharibazaar.api.inventory.service.SellabilityPolicy;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.domain.OrderActor;
import com.biharibazaar.api.order.domain.OrderStateMachine;
import com.biharibazaar.api.order.domain.OrderStatus;
import com.biharibazaar.api.order.event.OrderDeliveredEvent;
import com.biharibazaar.api.order.event.OrderOutForDeliveryEvent;
import com.biharibazaar.api.order.event.OrderShippedEvent;
import com.biharibazaar.api.order.repository.CustomerOrderRepository;
import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.shipping.domain.Shipment;
import com.biharibazaar.api.shipping.domain.ShipmentEvent;
import com.biharibazaar.api.shipping.domain.ShipmentItem;
import com.biharibazaar.api.shipping.domain.ShipmentKind;
import com.biharibazaar.api.shipping.domain.ShipmentStatus;
import com.biharibazaar.api.shipping.dto.BookShipmentRequest;
import com.biharibazaar.api.shipping.dto.PackRequest;
import com.biharibazaar.api.shipping.dto.PriorNoticeRequest;
import com.biharibazaar.api.shipping.dto.ScanRequest;
import com.biharibazaar.api.shipping.dto.ShippingCostRequest;
import com.biharibazaar.api.shipping.dto.TrackingUpdateRequest;
import com.biharibazaar.api.shipping.dto.WarehouseOrderResponse;
import com.biharibazaar.api.shipping.dto.WarehouseOrderSummary;
import com.biharibazaar.api.shipping.provider.ShippingProvider;
import com.biharibazaar.api.shipping.repository.ShipmentEventRepository;
import com.biharibazaar.api.shipping.repository.ShipmentRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Every change is one short transaction under the order's lock. Provider calls happen outside it.
 */
@Slf4j
@Service
@PreAuthorize(Role.HAS_WAREHOUSE)
public class FulfilmentServiceImpl implements FulfilmentService {

    private static final List<OrderStatus> WORK = List.of(OrderStatus.PAID, OrderStatus.PROCESSING, OrderStatus.PACKED);
    private static final List<ShipmentStatus> OPEN =
            Arrays.stream(ShipmentStatus.values()).filter(ShipmentStatus::isOpen).toList();
    /** Orders whose parcels must stay in the warehouse. */
    private static final Set<OrderStatus> BLOCKED = EnumSet.of(OrderStatus.ON_HOLD, OrderStatus.CANCELLED,
            OrderStatus.REFUNDED, OrderStatus.EXPIRED);

    private final LockRetryTemplate transactions;
    private final CustomerOrderRepository orderRepository;
    private final ShipmentRepository shipmentRepository;
    private final ShipmentEventRepository eventRepository;
    private final OrderDocumentRepository documentRepository;
    private final StockBatchRepository batchRepository;
    private final InventoryReservationService reservations;
    private final SellabilityPolicy sellabilityPolicy;
    private final OrderStateMachine stateMachine;
    private final OutboxPublisher outbox;
    private final FulfilmentViews views;
    private final PriorNoticePolicy priorNoticePolicy;
    private final Clock clock;
    private final Map<String, ShippingProvider> providers;

    public FulfilmentServiceImpl(LockRetryTemplate transactions, CustomerOrderRepository orderRepository,
                                 ShipmentRepository shipmentRepository, ShipmentEventRepository eventRepository,
                                 OrderDocumentRepository documentRepository, StockBatchRepository batchRepository,
                                 InventoryReservationService reservations, SellabilityPolicy sellabilityPolicy,
                                 OrderStateMachine stateMachine, OutboxPublisher outbox, FulfilmentViews views,
                                 PriorNoticePolicy priorNoticePolicy, Clock clock, List<ShippingProvider> providers) {
        this.transactions = transactions;
        this.orderRepository = orderRepository;
        this.shipmentRepository = shipmentRepository;
        this.eventRepository = eventRepository;
        this.documentRepository = documentRepository;
        this.batchRepository = batchRepository;
        this.reservations = reservations;
        this.sellabilityPolicy = sellabilityPolicy;
        this.stateMachine = stateMachine;
        this.outbox = outbox;
        this.views = views;
        this.priorNoticePolicy = priorNoticePolicy;
        this.clock = clock;
        this.providers = providers.stream().collect(Collectors.toMap(ShippingProvider::code, Function.identity()));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<WarehouseOrderSummary> queue(OrderStatus status, int page, int size) {
        if (status != null && !WORK.contains(status)) {
            throw ValidationException.ofField("status", "must be PAID, PROCESSING or PACKED", "OneOf");
        }
        Page<CustomerOrder> orders = shipmentRepository.findWork(status == null ? WORK : List.of(status), status == null,
                OPEN, PageRequest.of(page, size));
        return PageResponse.of(orders, order -> new WarehouseOrderSummary(order.getPublicId(), order.getOrderNumber(),
                order.getStatus(), order.getServiceLevel(), order.getShippingAddress().getStateCode(), order.getPaidAt()));
    }

    @Override
    @Transactional(readOnly = true)
    public WarehouseOrderResponse get(String orderPublicId) {
        return views.order(orderRepository.findByPublicId(orderPublicId)
                .filter(order -> order.getPaymentStatus().isCaptured())
                .orElseThrow(() -> NotFoundException.of("Order", orderPublicId)));
    }

    @Override
    public WarehouseOrderResponse startPicking(String staffId, String orderPublicId) {
        return locked(orderPublicId, order -> {
            requireActive(order);
            boolean toPick = order.getStatus() == OrderStatus.PAID || order.getStatus() == OrderStatus.PROCESSING;
            Shipment shipment = findOpen(order)
                    .or(() -> toPick ? Optional.of(shipmentRepository.save(Shipment.original(order))) : Optional.empty())
                    .orElseThrow(FulfilmentServiceImpl::noOpenShipment);
            if (shipment.getStatus() == ShipmentStatus.READY) {
                shipment.startPicking(allocate(shipment));
            }
            if (shipment.getKind() == ShipmentKind.ORIGINAL && order.getStatus() == OrderStatus.PAID) {
                stateMachine.transition(order, OrderStatus.PROCESSING, OrderActor.staff(staffId), null);
            }
        });
    }

    @Override
    public WarehouseOrderResponse scan(String staffId, String orderPublicId, ScanRequest request) {
        return locked(orderPublicId, order -> {
            Shipment shipment = requireOpen(order, OrderStatus.PROCESSING);
            if (shipment.getStatus() != ShipmentStatus.PICKING) {
                throw new ConflictException(ErrorCode.SHIPMENT_STATE_CONFLICT,
                        "Items can only be scanned while picking; the shipment is " + shipment.getStatus() + ".");
            }
            views.findPick(shipment, request.code(), request.batchNo())
                    .pick(request.quantity() == null ? 1 : request.quantity(), staffId, Instant.now(clock));
        });
    }

    @Override
    public WarehouseOrderResponse pack(String staffId, String orderPublicId, PackRequest request) {
        return locked(orderPublicId, order -> {
            Shipment shipment = requireOpen(order, OrderStatus.PROCESSING, OrderStatus.PACKED);
            if (!shipment.isPicked()) {
                throw new BusinessRuleException(ErrorCode.PICK_INCOMPLETE, "Scan every item before packing.");
            }
            if (request.grossWeightG() < shipment.netWeightG()) {
                throw ValidationException.ofField("grossWeightG", "cannot be less than the net weight of "
                        + shipment.netWeightG() + " g", "Min");
            }
            shipment.pack(new Shipment.Box(request.boxName(), request.lengthMm(), request.widthMm(), request.heightMm(),
                    request.grossWeightG()), now());
            if (shipment.getKind() == ShipmentKind.ORIGINAL && order.getStatus() == OrderStatus.PROCESSING) {
                stateMachine.transition(order, OrderStatus.PACKED, OrderActor.staff(staffId), null);
            }
        });
    }

    @Override
    public WarehouseOrderResponse recordPriorNotice(String staffId, String orderPublicId, PriorNoticeRequest request) {
        return locked(orderPublicId, order -> {
            findOpen(order).orElseThrow(FulfilmentServiceImpl::noOpenShipment)
                    .recordPriorNotice(request.confirmationNumber());
            log.info("FDA Prior Notice recorded for order {} by {}", order.getOrderNumber(), staffId);
        });
    }

    @Override
    public WarehouseOrderResponse book(String staffId, String orderPublicId, BookShipmentRequest request) {
        ShippingProvider provider = Optional.ofNullable(providers.get(request.provider().strip().toUpperCase(Locale.ROOT)))
                .orElseThrow(() -> ValidationException.ofField("provider",
                        "must be one of " + String.join(", ", providers.keySet()), "OneOf"));
        ShippingProvider.Parcel parcel = transactions.execute(() -> {
            CustomerOrder order = lock(orderPublicId);
            Shipment shipment = requireOpen(order, OrderStatus.PACKED);
            if (shipment.getStatus() != ShipmentStatus.PACKED && shipment.getStatus() != ShipmentStatus.BOOKED) {
                throw new ConflictException(ErrorCode.SHIPMENT_STATE_CONFLICT, "Pack the shipment before booking it.");
            }
            return new ShippingProvider.Parcel(shipment.getStockReference(), order.getShippingAddress(),
                    shipment.getLengthMm(), shipment.getWidthMm(), shipment.getHeightMm(), shipment.getGrossWeightG());
        });
        ShippingProvider.BookedShipment booked = provider.createShipment(new ShippingProvider.BookingRequest(parcel,
                request.carrier(), request.trackingNumber(), request.trackingUrl()));
        return locked(orderPublicId, order -> requireOpen(order, OrderStatus.PACKED)
                .book(provider.code(), booked.carrier(), booked.trackingNumber(), booked.trackingUrl()));
    }

    @Override
    public WarehouseOrderResponse cancelBooking(String staffId, String orderPublicId) {
        Shipment booked = transactions.execute(() -> findOpen(lock(orderPublicId))
                .filter(shipment -> shipment.getStatus() == ShipmentStatus.BOOKED)
                .orElseThrow(() -> new ConflictException(ErrorCode.SHIPMENT_STATE_CONFLICT, "There is no booking to cancel.")));
        providers.get(booked.getProvider()).cancelShipment(booked.getTrackingNumber());
        return locked(orderPublicId, order -> {
            findOpen(order).filter(shipment -> booked.getTrackingNumber().equals(shipment.getTrackingNumber()))
                    .ifPresent(Shipment::cancelBooking);
            log.info("Booking {} of order {} cancelled by {}", booked.getTrackingNumber(), order.getOrderNumber(), staffId);
        });
    }

    @Override
    public WarehouseOrderResponse handOver(String staffId, String orderPublicId) {
        return locked(orderPublicId, order -> {
            Shipment shipment = requireOpen(order, OrderStatus.PACKED);
            if (priorNoticePolicy.isRequired(shipment) && shipment.getPriorNoticeNumber() == null) {
                throw new BusinessRuleException(ErrorCode.PRIOR_NOTICE_REQUIRED,
                        "Enter the FDA Prior Notice confirmation number first.");
            }
            if (shipment.getStatus() != ShipmentStatus.BOOKED) {
                throw new ConflictException(ErrorCode.SHIPMENT_STATE_CONFLICT, "Book the courier before shipping.");
            }
            // Documents made before the last change could show another weight, air waybill or Prior Notice.
            for (DocumentType type : List.of(DocumentType.COMMERCIAL_INVOICE, DocumentType.PACKING_LIST)) {
                if (!documentRepository.existsByShipmentIdAndTypeAndCreatedAtGreaterThanEqual(shipment.getId(), type,
                        shipment.getUpdatedAt())) {
                    throw new BusinessRuleException(ErrorCode.DOCUMENTS_REQUIRED,
                            "The parcel has changed since its documents were made. Create and print them again.");
                }
            }
            Instant now = now();
            shipment.handOver(now);
            requireAllocated(shipment, reservations.allocations(shipment.getStockReference()));
            reservations.consume(shipment.getStockReference());
            eventRepository.save(new ShipmentEvent(shipment.getId(), ShipmentStatus.SHIPPED,
                    "Handed to " + shipment.getCarrier(), null, now, staffId));
            if (shipment.getKind() == ShipmentKind.ORIGINAL) {
                stateMachine.transition(order, OrderStatus.SHIPPED, OrderActor.staff(staffId),
                        shipment.getCarrier() + " " + shipment.getTrackingNumber());
            }
            outbox.publish(order.getPublicId(),
                    new OrderShippedEvent(order.getPublicId(), order.getOrderNumber(), shipment.getPublicId()));
        });
    }

    @Override
    public WarehouseOrderResponse recordShippingCost(String shipmentPublicId, ShippingCostRequest request) {
        return transactions.execute(() -> {
            CustomerOrder order = shipmentRepository.findOrderId(shipmentPublicId)
                    .flatMap(orderRepository::findByIdForUpdate)
                    .orElseThrow(() -> NotFoundException.of("Shipment", shipmentPublicId));
            Shipment shipment = shipmentRepository.findByPublicId(shipmentPublicId).orElseThrow();
            shipment.recordShippingCost(Money.ofMajor(request.amount(), request.currency()));
            log.info("Shipping cost recorded for shipment {}", shipmentPublicId);
            return views.order(order);
        });
    }

    @Override
    public WarehouseOrderResponse track(String staffId, String shipmentPublicId, TrackingUpdateRequest request) {
        if (!request.status().isHandedOver() || request.status() == ShipmentStatus.SHIPPED) {
            throw ValidationException.ofField("status", "is not a tracking status", "OneOf");
        }
        return transactions.execute(() -> {
            CustomerOrder order = shipmentRepository.findOrderId(shipmentPublicId)
                    .flatMap(orderRepository::findByIdForUpdate)
                    .orElseThrow(() -> NotFoundException.of("Shipment", shipmentPublicId));
            Shipment shipment = shipmentRepository.findByPublicId(shipmentPublicId).orElseThrow();
            if (!shipment.getStatus().isHandedOver()) {
                throw new ConflictException(ErrorCode.SHIPMENT_STATE_CONFLICT, "The courier does not have this parcel yet.");
            }
            Instant now = now();
            Instant occurredAt = request.occurredAt() == null ? now : request.occurredAt().truncatedTo(ChronoUnit.MICROS);
            if (occurredAt.isAfter(now.plusSeconds(60)) || occurredAt.isBefore(shipment.getShippedAt())) {
                throw ValidationException.ofField("occurredAt", "must be between the handover and now", "Range");
            }
            List<ShipmentEvent> events = eventRepository.findByShipmentIdOrderByOccurredAtAscIdAsc(shipment.getId());
            boolean repeated = events.stream().anyMatch(event -> event.getStatus() == request.status()
                    && event.getOccurredAt().equals(occurredAt));
            if (!repeated) {
                boolean latest = !occurredAt.isBefore(events.getLast().getOccurredAt());
                eventRepository.save(new ShipmentEvent(shipment.getId(), request.status(), request.description().strip(),
                        request.location() == null || request.location().isBlank() ? null : request.location().strip(),
                        occurredAt, staffId));
                if (latest && shipment.getStatus() != request.status()) {
                    advance(order, shipment, request, occurredAt, staffId);
                }
            }
            return views.order(order);
        });
    }

    private void advance(CustomerOrder order, Shipment shipment, TrackingUpdateRequest request, Instant occurredAt,
                         String staffId) {
        shipment.track(request.status(), occurredAt);
        OrderStatus next = request.status().orderStatus();
        // A refunded or overridden order keeps its own status; the parcel is still tracked.
        if (shipment.getKind() == ShipmentKind.ORIGINAL && order.getStatus().isHandedOver()
                && OrderStateMachine.isAllowed(order, next)) {
            stateMachine.transition(order, next, OrderActor.staff(staffId), request.description().strip());
        }
        if (request.status() == ShipmentStatus.OUT_FOR_DELIVERY) {
            outbox.publish(order.getPublicId(), new OrderOutForDeliveryEvent(order.getPublicId(), order.getOrderNumber(),
                    shipment.getPublicId(), occurredAt));
        }
        if (request.status() == ShipmentStatus.DELIVERED) {
            outbox.publish(order.getPublicId(),
                    new OrderDeliveredEvent(order.getPublicId(), order.getOrderNumber(), shipment.getPublicId()));
        }
    }

    /**
     * The batches to pick. They were chosen first-expiry-first-out when the stock was held. If one can no
     * longer be sold, or would expire before delivery, all are chosen again.
     */
    private List<ReservationResult.Allocation> allocate(Shipment shipment) {
        String reference = shipment.getStockReference();
        List<ReservationResult.Allocation> allocations = reservations.allocations(reference);
        requireAllocated(shipment, allocations);
        LocalDate delivery = sellabilityPolicy.expectedDeliveryDate();
        boolean usable = batchRepository.findAllByIdForUpdate(allocations.stream()
                        .map(ReservationResult.Allocation::batchId).distinct().sorted().toList()).stream()
                .allMatch(batch -> batch.isSellable(delivery));
        if (usable) {
            return allocations;
        }
        log.warn("A batch held for {} can no longer be used; choosing batches again", reference);
        reservations.release(reference, "Batch can no longer be used");
        reservations.reserve(reference, shipment.getItems().stream()
                .map(item -> new ReservationLine(item.getOrderItem().getVariantId(), item.getQuantity())).toList());
        reservations.confirm(reference);
        return reservations.allocations(reference);
    }

    private static void requireAllocated(Shipment shipment, List<ReservationResult.Allocation> allocations) {
        Map<Long, Integer> held = allocations.stream().collect(Collectors.toMap(
                ReservationResult.Allocation::variantId, ReservationResult.Allocation::quantity, Integer::sum));
        Map<Long, Integer> needed = shipment.getItems().stream().collect(Collectors.toMap(
                item -> item.getOrderItem().getVariantId(), ShipmentItem::getQuantity, Integer::sum));
        if (!held.equals(needed)) {
            throw new ConflictException(ErrorCode.STOCK_NOT_ALLOCATED,
                    "The stock for this parcel is not allocated. Ask an admin to check the order.");
        }
    }

    /**
     * The open shipment, if its order may move on.
     *
     * @param expected where an order must be when this is its original parcel
     */
    private Shipment requireOpen(CustomerOrder order, OrderStatus... expected) {
        requireActive(order);
        Shipment shipment = findOpen(order).orElseThrow(FulfilmentServiceImpl::noOpenShipment);
        if (shipment.getKind() == ShipmentKind.ORIGINAL && !List.of(expected).contains(order.getStatus())) {
            throw new ConflictException(ErrorCode.SHIPMENT_STATE_CONFLICT,
                    "This step is not possible while the order is " + order.getStatus() + ".");
        }
        return shipment;
    }

    private static void requireActive(CustomerOrder order) {
        if (BLOCKED.contains(order.getStatus())) {
            throw new ConflictException(ErrorCode.SHIPMENT_STATE_CONFLICT,
                    "The order is " + order.getStatus() + ". Do not pack or ship it.");
        }
    }

    private Optional<Shipment> findOpen(CustomerOrder order) {
        return shipmentRepository.findByOrderIdOrderByIdAsc(order.getId()).stream()
                .filter(shipment -> shipment.getStatus().isOpen()).findFirst();
    }

    private WarehouseOrderResponse locked(String orderPublicId, Consumer<CustomerOrder> work) {
        return transactions.execute(() -> {
            CustomerOrder order = lock(orderPublicId);
            work.accept(order);
            return views.order(order);
        });
    }

    private CustomerOrder lock(String orderPublicId) {
        return orderRepository.findIdByPublicId(orderPublicId).flatMap(orderRepository::findByIdForUpdate)
                .orElseThrow(() -> NotFoundException.of("Order", orderPublicId));
    }

    /** Microseconds, as the database stores them. */
    private Instant now() {
        return Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
    }

    private static ConflictException noOpenShipment() {
        return new ConflictException(ErrorCode.NO_OPEN_SHIPMENT, "This order has no parcel to work on.");
    }
}
