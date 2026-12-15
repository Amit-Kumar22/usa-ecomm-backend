package com.biharibazaar.api.shipping.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.inventory.service.ReservationResult;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.domain.OrderItem;
import com.biharibazaar.api.order.domain.OrderStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * One parcel of an order, from picking to delivery. Only change it while holding its order's lock. An
 * order has at most one open shipment at a time.
 */
@Getter
@AuditTrail
@Entity
@Table(name = "shipments")
public class Shipment extends BaseEntity {

    @Column(name = "order_id", nullable = false, updatable = false)
    private Long orderId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "kind", nullable = false, length = 16, updatable = false)
    private ShipmentKind kind;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 24)
    private ShipmentStatus status;

    @Column(name = "stock_reference", nullable = false, length = 64, updatable = false)
    private String stockReference;

    @Column(name = "box_name", length = 64)
    private String boxName;

    @Column(name = "length_mm")
    private Integer lengthMm;

    @Column(name = "width_mm")
    private Integer widthMm;

    @Column(name = "height_mm")
    private Integer heightMm;

    @Column(name = "gross_weight_g")
    private Integer grossWeightG;

    @Column(name = "packed_at")
    private Instant packedAt;

    @Column(name = "provider", length = 32)
    private String provider;

    @Column(name = "carrier", length = 64)
    private String carrier;

    @Column(name = "tracking_number", length = 64)
    private String trackingNumber;

    @Column(name = "tracking_url", length = 512)
    private String trackingUrl;

    @Column(name = "shipping_cost_minor")
    private Long shippingCostMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "shipping_cost_currency", length = 3)
    private String shippingCostCurrency;

    @Column(name = "prior_notice_number", length = 32)
    private String priorNoticeNumber;

    @Column(name = "shipped_at")
    private Instant shippedAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @OneToMany(mappedBy = "shipment", cascade = CascadeType.ALL)
    @OrderBy("id ASC")
    private List<ShipmentItem> items = new ArrayList<>();

    @OneToMany(mappedBy = "shipment", cascade = CascadeType.ALL)
    @OrderBy("id ASC")
    private List<ShipmentPick> picks = new ArrayList<>();

    protected Shipment() {
        // Required by JPA.
    }

    private Shipment(Long orderId, ShipmentKind kind, String stockReference) {
        this.orderId = Objects.requireNonNull(orderId);
        this.kind = kind;
        this.stockReference = Objects.requireNonNull(stockReference);
        this.status = ShipmentStatus.READY;
    }

    /**
     * The whole order, using the stock held for it at checkout.
     */
    public static Shipment original(CustomerOrder order) {
        Shipment shipment = new Shipment(order.getId(), ShipmentKind.ORIGINAL, order.getOrderNumber());
        order.getItems().forEach(item -> shipment.items.add(new ShipmentItem(shipment, item, item.getQuantity(), null)));
        return shipment;
    }

    /**
     * @param stockReference the reservation made for the replacement items
     */
    public static Shipment reship(CustomerOrder order, String stockReference, List<ReshipLine> lines) {
        Shipment shipment = new Shipment(order.getId(), ShipmentKind.RESHIP, stockReference);
        lines.forEach(line -> shipment.items.add(new ShipmentItem(shipment, line.item(), line.quantity(), line.exchange())));
        return shipment;
    }

    /**
     * @param exchange the size sent instead of the ordered one, or {@code null} to send the same item
     */
    public record ReshipLine(OrderItem item, int quantity, ShipmentItem.Exchange exchange) {
    }

    public List<ShipmentItem> getItems() {
        return Collections.unmodifiableList(items);
    }

    public List<ShipmentPick> getPicks() {
        return Collections.unmodifiableList(picks);
    }

    public boolean isPicked() {
        return !picks.isEmpty() && picks.stream().allMatch(pick -> pick.remaining() == 0);
    }

    public int netWeightG() {
        return items.stream().mapToInt(item -> Math.multiplyExact(item.netWeightG(), item.getQuantity()))
                .reduce(0, Math::addExact);
    }

    /**
     * @param allocations what to take from which batch
     */
    public void startPicking(List<ReservationResult.Allocation> allocations) {
        requireStatus(ShipmentStatus.READY);
        allocations.forEach(allocation -> picks.add(
                new ShipmentPick(this, allocation.batchId(), allocation.variantId(), allocation.quantity())));
        this.status = ShipmentStatus.PICKING;
    }

    /**
     * Can be repeated to correct the box until the shipment is booked.
     */
    public void pack(Box box, Instant now) {
        requireStatus(ShipmentStatus.PICKING, ShipmentStatus.PACKED);
        this.boxName = box.name();
        this.lengthMm = box.lengthMm();
        this.widthMm = box.widthMm();
        this.heightMm = box.heightMm();
        this.grossWeightG = box.grossWeightG();
        this.packedAt = now;
        this.status = ShipmentStatus.PACKED;
    }

    /**
     * Can be repeated to correct the booking until the shipment is handed over.
     */
    public void book(String newProvider, String newCarrier, String newTrackingNumber, String newTrackingUrl) {
        requireStatus(ShipmentStatus.PACKED, ShipmentStatus.BOOKED);
        this.provider = Objects.requireNonNull(newProvider);
        this.carrier = Objects.requireNonNull(newCarrier);
        this.trackingNumber = Objects.requireNonNull(newTrackingNumber);
        this.trackingUrl = newTrackingUrl;
        this.status = ShipmentStatus.BOOKED;
    }

    public void cancelBooking() {
        requireStatus(ShipmentStatus.BOOKED);
        this.provider = null;
        this.carrier = null;
        this.trackingNumber = null;
        this.trackingUrl = null;
        this.status = ShipmentStatus.PACKED;
    }

    /**
     * What the courier billed us, for the cost report. Can be entered or corrected at any time, as bills
     * often arrive after delivery.
     */
    public void recordShippingCost(Money cost) {
        if (status == ShipmentStatus.CANCELLED) {
            throw new ConflictException(ErrorCode.SHIPMENT_STATE_CONFLICT, "This shipment was cancelled.");
        }
        this.shippingCostMinor = cost.amountMinor();
        this.shippingCostCurrency = cost.currency();
    }

    public Money shippingCost() {
        return shippingCostMinor == null ? null : Money.ofMinor(shippingCostMinor, shippingCostCurrency);
    }

    public void recordPriorNotice(String confirmationNumber) {
        requireStatus(ShipmentStatus.READY, ShipmentStatus.PICKING, ShipmentStatus.PACKED, ShipmentStatus.BOOKED);
        this.priorNoticeNumber = Objects.requireNonNull(confirmationNumber);
    }

    public void handOver(Instant now) {
        requireStatus(ShipmentStatus.BOOKED);
        this.status = ShipmentStatus.SHIPPED;
        this.shippedAt = now;
    }

    public void track(ShipmentStatus next, Instant occurredAt) {
        if (!status.canMoveTo(next)) {
            throw conflict("A shipment cannot change from " + status + " to " + next + ".");
        }
        this.status = next;
        if (next == ShipmentStatus.DELIVERED) {
            this.deliveredAt = occurredAt;
        }
    }

    /**
     * Follows an order status that a SUPER_ADMIN corrected.
     */
    public void correct(OrderStatus corrected) {
        this.status = Arrays.stream(ShipmentStatus.values()).filter(s -> s.orderStatus() == corrected).findFirst()
                .orElseThrow();
        if (status != ShipmentStatus.DELIVERED) {
            this.deliveredAt = null;
        }
    }

    public void cancel() {
        requireStatus(ShipmentStatus.READY, ShipmentStatus.PICKING, ShipmentStatus.PACKED, ShipmentStatus.BOOKED);
        this.status = ShipmentStatus.CANCELLED;
    }

    private void requireStatus(ShipmentStatus... expected) {
        if (!List.of(expected).contains(status)) {
            throw conflict("This step is not possible while the shipment is " + status + ".");
        }
    }

    private static ConflictException conflict(String message) {
        return new ConflictException(ErrorCode.SHIPMENT_STATE_CONFLICT, message);
    }

    public record Box(String name, int lengthMm, int widthMm, int heightMm, int grossWeightG) {
    }
}
