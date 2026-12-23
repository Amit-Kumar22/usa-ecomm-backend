package com.biharibazaar.api.order.service;

import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.notification.NotificationService;
import com.biharibazaar.api.notification.OrderEmail;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.domain.ShippingAddress;
import com.biharibazaar.api.order.dto.DeliveryEstimateResponse;
import com.biharibazaar.api.order.event.OrderCancelledEvent;
import com.biharibazaar.api.order.event.OrderPaidEvent;
import com.biharibazaar.api.order.event.OrderRefundedEvent;
import com.biharibazaar.api.order.event.OrderReviewRequiredEvent;
import com.biharibazaar.api.order.event.PaymentFailedEvent;
import com.biharibazaar.api.order.repository.CustomerOrderRepository;
import com.biharibazaar.api.payment.config.PaymentProperties;
import com.biharibazaar.api.user.service.AdminRecipients;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Sends order emails for outbox events.
 */
@Component
@RequiredArgsConstructor
public class OrderNotificationListener {

    private final CustomerOrderRepository orderRepository;
    private final CustomerRecipients customerRecipients;
    private final AdminRecipients adminRecipients;
    private final NotificationService notificationService;
    private final PaymentProperties paymentProperties;
    private final Clock clock;

    @EventListener
    public void onPaid(OrderPaidEvent event) {
        CustomerOrder order = require(event.orderId());
        customerRecipients.forOrder(event.orderId())
                .ifPresent(recipient -> notificationService.sendOrderConfirmation(recipient, email(order)));
    }

    @EventListener
    public void onPaymentFailed(PaymentFailedEvent event) {
        CustomerOrder order = require(event.orderId());
        Instant now = Instant.now(clock);
        Instant payableUntil = order.isPayable(now) ? order.getPaymentExpiresAt() : null;
        customerRecipients.forOrder(event.orderId()).ifPresent(recipient -> notificationService.sendPaymentFailed(
                recipient, ref(event.orderId(), event.orderNumber()), event.paymentId(), payableUntil));
    }

    @EventListener
    public void onCancelled(OrderCancelledEvent event) {
        customerRecipients.forOrder(event.orderId()).ifPresent(recipient -> notificationService.sendOrderCancelled(
                recipient, ref(event.orderId(), event.orderNumber()), event.refundStarted()));
    }

    @EventListener
    public void onRefunded(OrderRefundedEvent event) {
        customerRecipients.forOrder(event.orderId()).ifPresent(recipient -> notificationService.sendRefundIssued(recipient,
                ref(event.orderId(), event.orderNumber()), event.refundId(),
                Money.ofMinor(event.amountMinor(), event.currency()).toString()));
    }

    @EventListener
    public void onReviewRequired(OrderReviewRequiredEvent event) {
        String eventKey = event.orderId() + ":" + event.reason() + ":" + event.paymentId();
        adminRecipients.resolve(paymentProperties.alertRecipients()).forEach(recipient ->
                notificationService.sendOrderReviewAlert(recipient, ref(event.orderId(), event.orderNumber()),
                        event.reason().description(), eventKey));
    }

    private static NotificationService.OrderRef ref(String orderId, String orderNumber) {
        return new NotificationService.OrderRef(orderId, orderNumber);
    }

    private CustomerOrder require(String orderId) {
        return orderRepository.findByPublicId(orderId)
                .orElseThrow(() -> new IllegalStateException("Order " + orderId + " does not exist"));
    }

    private static OrderEmail email(CustomerOrder order) {
        ShippingAddress address = order.getShippingAddress();
        return new OrderEmail(order.getPublicId(), order.getOrderNumber(), order.getItems().stream()
                .map(item -> new OrderEmail.Item(item.getProductName() + " (" + item.getVariantName() + ")",
                        item.getQuantity(), order.money(item.getUnitPriceMinor()).times(item.getQuantity()).toString()))
                .toList(),
                List.of(new OrderEmail.Amount("Discount", order.money(-order.getComboDiscountMinor() - order.getCouponDiscountMinor()).toString()),
                        new OrderEmail.Amount("Shipping", order.money(order.getShippingFeeMinor()).toString()),
                        new OrderEmail.Amount("Packaging", order.money(order.getPackagingFeeMinor()).toString()),
                        new OrderEmail.Amount("Import duties and customs fees",
                                order.money(order.getImportDutiesMinor() + order.getCustomsFeesMinor()).toString()),
                        new OrderEmail.Amount("Sales tax", order.money(order.getSalesTaxMinor()).toString()),
                        new OrderEmail.Amount("Points and store credit",
                                order.money(-order.getPointsDiscountMinor() - order.getStoreCreditMinor()).toString())),
                order.total().toString(),
                Stream.of(address.getFullName(), address.getLine1(), address.getLine2(),
                        address.getCity() + ", " + address.getStateCode() + " " + address.getZip())
                        .filter(Objects::nonNull).toList(),
                DeliveryEstimateResponse.of(order.getDeliveryMinBusinessDays(), order.getDeliveryMaxBusinessDays()).label());
    }
}
