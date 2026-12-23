package com.biharibazaar.api.order.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.catalog.service.StorefrontVariant;
import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.pricing.service.PriceBreakdown;
import com.biharibazaar.api.shipping.domain.ServiceLevel;
import com.biharibazaar.api.shipping.service.Parcel;
import com.biharibazaar.api.shipping.service.ShippingQuote;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * A customer's order. Prices, duties, weights, products and the address are copied when it is placed
 * and never change; only its status and payment fields do. Orders are never deleted.
 */
@Getter
@AuditTrail
@Entity
@Table(name = "orders")
public class CustomerOrder extends BaseEntity {

    /** Delivered Duty Paid: the customer pays nothing on delivery. */
    public static final String INCOTERM = "DDP";

    @Column(name = "order_number", nullable = false, length = 32, updatable = false)
    private String orderNumber;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 24)
    private OrderStatus status;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "payment_status", nullable = false, length = 24)
    private OrderPaymentStatus paymentStatus;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "held_from", length = 24)
    private OrderStatus heldFrom;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency", nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(name = "items_subtotal_minor", nullable = false, updatable = false)
    private long itemsSubtotalMinor;

    @Column(name = "item_discount_minor", nullable = false, updatable = false)
    private long itemDiscountMinor;

    @Column(name = "combo_discount_minor", nullable = false, updatable = false)
    private long comboDiscountMinor;

    @Column(name = "coupon_discount_minor", nullable = false, updatable = false)
    private long couponDiscountMinor;

    @Column(name = "shipping_fee_minor", nullable = false, updatable = false)
    private long shippingFeeMinor;

    @Column(name = "packaging_fee_minor", nullable = false, updatable = false)
    private long packagingFeeMinor;

    @Column(name = "import_duties_minor", nullable = false, updatable = false)
    private long importDutiesMinor;

    @Column(name = "customs_fees_minor", nullable = false, updatable = false)
    private long customsFeesMinor;

    @Column(name = "sales_tax_minor", nullable = false, updatable = false)
    private long salesTaxMinor;

    @Column(name = "points_redeemed", nullable = false, updatable = false)
    private long pointsRedeemed;

    @Column(name = "points_discount_minor", nullable = false, updatable = false)
    private long pointsDiscountMinor;

    @Column(name = "store_credit_minor", nullable = false, updatable = false)
    private long storeCreditMinor;

    @Column(name = "total_minor", nullable = false, updatable = false)
    private long totalMinor;

    @Column(name = "free_shipping_applied", nullable = false, updatable = false)
    private boolean freeShippingApplied;

    @Column(name = "coupon_id", updatable = false)
    private Long couponId;

    @Column(name = "coupon_code", length = 32, updatable = false)
    private String couponCode;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "incoterm", nullable = false, length = 3, updatable = false)
    private String incoterm = INCOTERM;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "service_level", nullable = false, length = 16, updatable = false)
    private ServiceLevel serviceLevel;

    @Column(name = "shipping_provider", nullable = false, length = 32, updatable = false)
    private String shippingProvider;

    @Column(name = "shipping_zone", length = 32, updatable = false)
    private String shippingZone;

    @Column(name = "delivery_min_business_days", nullable = false, updatable = false)
    private int deliveryMinBusinessDays;

    @Column(name = "delivery_max_business_days", nullable = false, updatable = false)
    private int deliveryMaxBusinessDays;

    @Column(name = "items_weight_g", nullable = false, updatable = false)
    private int itemsWeightG;

    @Column(name = "box_weight_g", nullable = false, updatable = false)
    private int boxWeightG;

    @Column(name = "volumetric_weight_g", nullable = false, updatable = false)
    private int volumetricWeightG;

    @Column(name = "chargeable_weight_g", nullable = false, updatable = false)
    private int chargeableWeightG;

    @Embedded
    private ShippingAddress shippingAddress;

    @Column(name = "payment_expires_at", nullable = false, updatable = false)
    private Instant paymentExpiresAt;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "capture_token", length = 36)
    private String captureToken;

    @Column(name = "capture_started_at")
    private Instant captureStartedAt;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "review_reason", length = 32)
    private OrderReviewReason reviewReason;

    @Column(name = "review_flagged_at")
    private Instant reviewFlaggedAt;

    @Column(name = "shipped_at")
    private Instant shippedAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancel_reason", length = 500)
    private String cancelReason;

    @Column(name = "expired_at")
    private Instant expiredAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.PERSIST)
    @OrderBy("id ASC")
    private List<OrderItem> items = new ArrayList<>();

    protected CustomerOrder() {
        // Required by JPA.
    }

    public CustomerOrder(String orderNumber, Long userId, ShippingAddress shippingAddress, PriceBreakdown price,
                         ShippingQuote shipping, Parcel parcel, Instant paymentExpiresAt) {
        this.orderNumber = Objects.requireNonNull(orderNumber);
        this.userId = Objects.requireNonNull(userId);
        this.status = OrderStatus.PENDING_PAYMENT;
        this.paymentStatus = OrderPaymentStatus.UNPAID;
        this.shippingAddress = Objects.requireNonNull(shippingAddress);
        this.currency = price.total().currency();
        this.itemsSubtotalMinor = price.itemsSubtotal().amountMinor();
        this.itemDiscountMinor = price.itemDiscount().amountMinor();
        this.comboDiscountMinor = price.comboDiscount().amountMinor();
        this.couponDiscountMinor = price.couponDiscount().amountMinor();
        this.shippingFeeMinor = price.shippingFee().amountMinor();
        this.packagingFeeMinor = price.packagingFee().amountMinor();
        this.importDutiesMinor = price.importDuties().amountMinor();
        this.customsFeesMinor = price.customsFees().amountMinor();
        this.salesTaxMinor = price.salesTax().amountMinor();
        this.totalMinor = price.total().amountMinor();
        this.freeShippingApplied = price.freeShippingApplied();
        if (price.coupon() != null) {
            this.couponId = price.coupon().id();
            this.couponCode = price.coupon().code();
        }
        this.serviceLevel = shipping.serviceLevel();
        this.shippingProvider = shipping.provider();
        this.shippingZone = shipping.zone();
        this.deliveryMinBusinessDays = shipping.estimate().minBusinessDays();
        this.deliveryMaxBusinessDays = shipping.estimate().maxBusinessDays();
        this.itemsWeightG = parcel.itemsWeightG();
        this.boxWeightG = parcel.boxWeightG();
        this.volumetricWeightG = parcel.volumetricWeightG();
        this.chargeableWeightG = parcel.chargeableWeightG();
        this.paymentExpiresAt = Objects.requireNonNull(paymentExpiresAt);
    }

    /**
     * Points and store credit used, taken off the total like a payment. Only before the order is saved.
     */
    public void applyRewards(long pointsRedeemed, Money pointsDiscount, Money storeCredit) {
        if (getId() != null) {
            throw new IllegalStateException("Rewards are applied before the order is saved");
        }
        this.pointsRedeemed = pointsRedeemed;
        this.pointsDiscountMinor = pointsDiscount.amountMinor();
        this.storeCreditMinor = storeCredit.amountMinor();
        this.totalMinor = totalMinor - pointsDiscountMinor - storeCreditMinor;
    }

    /** Goods after item, combo and coupon discounts. */
    public long goodsMinor() {
        return itemsSubtotalMinor - itemDiscountMinor - comboDiscountMinor - couponDiscountMinor;
    }

    public void addItem(StorefrontVariant variant, int quantity, PriceBreakdown.Line price) {
        items.add(new OrderItem(this, variant, quantity, price));
    }

    public List<OrderItem> getItems() {
        return Collections.unmodifiableList(items);
    }

    public Money money(long amountMinor) {
        return Money.ofMinor(amountMinor, currency);
    }

    public Money total() {
        return money(totalMinor);
    }

    /**
     * True while the customer can still pay. It turns false at the deadline, even before the expiry job
     * has run, because the stock is no longer guaranteed.
     */
    public boolean isPayable(Instant now) {
        return status == OrderStatus.PENDING_PAYMENT && now.isBefore(paymentExpiresAt);
    }

    /**
     * True while a capture is running or its result is unknown. Money may already have been taken, so the
     * order cannot expire and no other payment can start.
     */
    public boolean isCaptureInProgress() {
        return captureToken != null;
    }

    public boolean isCaptureStale(Instant now, Duration lease) {
        return captureToken != null && !now.isBefore(captureStartedAt.plus(lease));
    }

    /**
     * @param token identifies this attempt, so that an earlier one can no longer end it
     */
    public void beginCapture(String token, Instant now) {
        this.captureToken = Objects.requireNonNull(token);
        this.captureStartedAt = now;
    }

    public void endCapture() {
        this.captureToken = null;
        this.captureStartedAt = null;
    }

    public boolean isAwaitingPayment() {
        return status == OrderStatus.PENDING_PAYMENT || status == OrderStatus.PAYMENT_PENDING_REVIEW;
    }

    public void changePaymentStatus(OrderPaymentStatus newStatus) {
        this.paymentStatus = Objects.requireNonNull(newStatus);
    }

    /**
     * Asks an admin to look at the order without changing its status.
     */
    public void flagForReview(OrderReviewReason reason, Instant now) {
        this.reviewReason = Objects.requireNonNull(reason);
        this.reviewFlaggedAt = now;
    }

    public void recordCancelReason(String reason) {
        this.cancelReason = reason;
    }

    /**
     * True when the payment deadline has passed and nothing is being captured.
     */
    public boolean isExpirable(Instant now) {
        return status == OrderStatus.PENDING_PAYMENT && !isCaptureInProgress() && !now.isBefore(paymentExpiresAt);
    }

    /**
     * Only for {@link OrderStateMachine}, which checks and records the change.
     *
     * @param newHeldFrom where the order continues after a hold, or null
     */
    void changeStatus(OrderStatus newStatus, OrderStatus newHeldFrom, Instant now) {
        this.status = Objects.requireNonNull(newStatus);
        this.heldFrom = newHeldFrom;
        switch (newStatus) {
            case PAID -> this.paidAt = this.paidAt == null ? now : this.paidAt;
            case SHIPPED -> this.shippedAt = this.shippedAt == null ? now : this.shippedAt;
            // Again after a correction, so that customers keep the full time to report problems.
            case DELIVERED -> this.deliveredAt = now;
            case CANCELLED -> this.cancelledAt = now;
            case EXPIRED -> this.expiredAt = now;
            default -> {
                // The other statuses have no time of their own; the history has it.
            }
        }
    }
}
