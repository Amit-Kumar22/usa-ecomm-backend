package com.biharibazaar.api.notification.service;

import com.biharibazaar.api.notification.InventoryAlert;
import com.biharibazaar.api.notification.NotificationService;
import com.biharibazaar.api.notification.OrderEmail;
import com.biharibazaar.api.notification.config.NotificationProperties;
import com.biharibazaar.api.notification.domain.InAppReference;
import com.biharibazaar.api.notification.domain.NotificationTemplate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Writes every message: email subject and template, push and SMS text, and the in-app entry. The
 * {@link NotificationQueue} decides which channels the recipient gets.
 */
@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

    /**
     * Customers are in the US; deadlines in messages are shown in Eastern time, with the zone named.
     */
    private static final DateTimeFormatter US_TIME = DateTimeFormatter.ofPattern("MMM d, h:mm a z", Locale.US)
            .withZone(ZoneId.of("America/New_York"));

    private final NotificationQueue queue;
    private final NotificationLinks links;
    private final NotificationProperties properties;

    // ---------------------------------------------------------------- account

    @Override
    public void sendEmailVerificationCode(Recipient recipient, String code, Duration validity) {
        queue.enqueue(recipient, Message.of(NotificationTemplate.EMAIL_VERIFICATION, null)
                .email("Your " + brand() + " verification code", "email/email-verification",
                        Map.of("code", code, "validityMinutes", validity.toMinutes()))
                .build());
    }

    @Override
    public void sendSignInCode(Recipient recipient, String code, Duration validity) {
        queue.enqueue(recipient, Message.of(NotificationTemplate.SIGN_IN_CODE, null)
                .email("Your " + brand() + " sign-in code", "email/sign-in-code",
                        Map.of("code", code, "validityMinutes", validity.toMinutes()))
                .build());
    }

    @Override
    public void sendWelcome(Recipient recipient) {
        queue.enqueue(recipient, Message.of(NotificationTemplate.WELCOME, key("WELCOME", recipient.userId()))
                .email("Welcome to " + brand(), "email/welcome", Map.of("shopUrl", properties.storefrontUrl()))
                .inApp("Welcome to " + brand(), "Snacks and staples from Bihar, delivered to your door.", "/", null, null)
                .build());
    }

    @Override
    public void sendPasswordReset(Recipient recipient, String resetToken, Duration validity) {
        String link = links.withToken(properties.storefrontUrl(), properties.resetPasswordPath(), resetToken);
        queue.enqueue(recipient, Message.of(NotificationTemplate.PASSWORD_RESET, null)
                .email("Reset your " + brand() + " password", "email/password-reset",
                        Map.of("resetLink", link, "validityMinutes", validity.toMinutes()))
                .build());
    }

    @Override
    public void sendStaffInvitation(Recipient recipient, String inviteToken, Duration validity) {
        String link = links.withToken(properties.adminConsoleUrl(), properties.staffInvitePath(), inviteToken);
        queue.enqueue(recipient, Message.of(NotificationTemplate.STAFF_INVITATION, null)
                .email("You have been invited to " + brand(), "email/staff-invitation",
                        Map.of("inviteLink", link, "validityHours", validity.toHours()))
                .build());
    }

    @Override
    public void sendPasswordChanged(Recipient recipient) {
        queue.enqueue(recipient, Message.of(NotificationTemplate.PASSWORD_CHANGED, null)
                .email("Your " + brand() + " password was changed", "email/password-changed", Map.of())
                .build());
    }

    // ---------------------------------------------------------------- orders

    @Override
    public void sendOrderConfirmation(Recipient recipient, OrderEmail order) {
        String title = "Order " + order.orderNumber() + " confirmed";
        String body = "Thank you! We have your payment of " + order.total() + " and are preparing your parcel.";
        queue.enqueue(recipient, Message.of(NotificationTemplate.ORDER_CONFIRMED, "ORDER_CONFIRMED:" + order.orderId())
                .email("Your " + brand() + " order " + order.orderNumber(), "email/order-confirmation",
                        Map.of("order", order, "orderUrl", links.order(order.orderId())))
                .push(title, body, data("ORDER_CONFIRMED", "orderId", order.orderId()))
                .inApp(title, body, links.orderPath(order.orderId()), InAppReference.ORDER, order.orderId())
                .build());
    }

    @Override
    public void sendPaymentFailed(Recipient recipient, OrderRef order, String paymentId, Instant payableUntil) {
        String deadline = payableUntil == null ? null : US_TIME.format(payableUntil);
        String body = deadline == null
                ? "Your payment did not go through and the order was not placed."
                : "Your payment did not go through. Try again or use another card before " + deadline + ".";
        Map<String, Object> variables = new HashMap<>(Map.of("orderNumber", order.orderNumber(),
                "orderUrl", links.order(order.orderId()), "cartUrl", links.cart()));
        variables.put("deadline", deadline);
        queue.enqueue(recipient, Message.of(NotificationTemplate.PAYMENT_FAILED, "PAYMENT_FAILED:" + paymentId)
                .email("Payment for order " + order.orderNumber() + " did not go through", "email/payment-failed", variables)
                .push("Payment did not go through", body, data("PAYMENT_FAILED", "orderId", order.orderId()))
                .inApp("Payment for " + order.orderNumber() + " did not go through", body,
                        links.orderPath(order.orderId()), InAppReference.ORDER, order.orderId())
                .build());
    }

    @Override
    public void sendOrderShipped(Recipient recipient, OrderRef order, Parcel parcel) {
        Map<String, Object> variables = new HashMap<>(Map.of("orderNumber", order.orderNumber(), "carrier", parcel.carrier(),
                "trackingNumber", parcel.trackingNumber(), "orderUrl", links.order(order.orderId())));
        variables.put("trackingUrl", parcel.trackingUrl());
        String body = "Your parcel is on its way with " + parcel.carrier() + ". Tracking number " + parcel.trackingNumber() + ".";
        queue.enqueue(recipient, Message.of(NotificationTemplate.ORDER_SHIPPED, "ORDER_SHIPPED:" + parcel.shipmentId())
                .email("Order " + order.orderNumber() + " is on its way", "email/order-shipped", variables)
                .push("Order " + order.orderNumber() + " shipped", body, data("ORDER_SHIPPED", "orderId", order.orderId()))
                .sms(brand() + ": order " + order.orderNumber() + " shipped with " + parcel.carrier() + ", tracking "
                        + parcel.trackingNumber() + (parcel.trackingUrl() == null ? "" : " " + parcel.trackingUrl()))
                .inApp("Order " + order.orderNumber() + " shipped", body, links.orderPath(order.orderId()),
                        InAppReference.ORDER, order.orderId())
                .build());
    }

    @Override
    public void sendOrderOutForDelivery(Recipient recipient, OrderRef order, Parcel parcel, Instant occurredAt) {
        Map<String, Object> variables = new HashMap<>(Map.of("orderNumber", order.orderNumber(), "carrier", parcel.carrier(),
                "trackingNumber", parcel.trackingNumber(), "orderUrl", links.order(order.orderId())));
        variables.put("trackingUrl", parcel.trackingUrl());
        String body = "Your parcel is out for delivery today with " + parcel.carrier() + ".";
        queue.enqueue(recipient, Message.of(NotificationTemplate.ORDER_OUT_FOR_DELIVERY,
                        "ORDER_OUT_FOR_DELIVERY:" + parcel.shipmentId() + ":" + occurredAt.toEpochMilli())
                .email("Order " + order.orderNumber() + " is out for delivery", "email/order-out-for-delivery", variables)
                .push("Out for delivery", body, data("ORDER_OUT_FOR_DELIVERY", "orderId", order.orderId()))
                .sms(brand() + ": order " + order.orderNumber() + " is out for delivery today.")
                .inApp("Order " + order.orderNumber() + " is out for delivery", body, links.orderPath(order.orderId()),
                        InAppReference.ORDER, order.orderId())
                .build());
    }

    @Override
    public void sendOrderDelivered(Recipient recipient, OrderRef order, String shipmentId, List<ReviewableProduct> products) {
        List<Map<String, String>> reviewLinks = products.stream()
                .map(product -> Map.of("name", product.name(), "url", links.review(product.slug()))).toList();
        String body = "Your parcel was delivered. Enjoy, and tell other shoppers what you think!";
        queue.enqueue(recipient, Message.of(NotificationTemplate.ORDER_DELIVERED, "ORDER_DELIVERED:" + shipmentId)
                .email("Order " + order.orderNumber() + " was delivered", "email/order-delivered",
                        Map.of("orderNumber", order.orderNumber(), "orderUrl", links.order(order.orderId()),
                                "products", reviewLinks))
                .push("Order " + order.orderNumber() + " delivered", body, data("ORDER_DELIVERED", "orderId", order.orderId()))
                .sms(brand() + ": order " + order.orderNumber() + " was delivered. Enjoy!")
                .inApp("Order " + order.orderNumber() + " delivered", body, links.orderPath(order.orderId()),
                        InAppReference.ORDER, order.orderId())
                .build());
    }

    @Override
    public void sendOrderCancelled(Recipient recipient, OrderRef order, boolean refundStarted) {
        String body = refundStarted ? "Your order was cancelled. The refund is on its way to your PayPal account or card."
                : "Your order was cancelled.";
        queue.enqueue(recipient, Message.of(NotificationTemplate.ORDER_CANCELLED, "ORDER_CANCELLED:" + order.orderId())
                .email("Order " + order.orderNumber() + " was cancelled", "email/order-cancelled",
                        Map.of("orderNumber", order.orderNumber(), "refundStarted", refundStarted,
                                "orderUrl", links.order(order.orderId())))
                .push("Order " + order.orderNumber() + " cancelled", body, data("ORDER_CANCELLED", "orderId", order.orderId()))
                .inApp("Order " + order.orderNumber() + " cancelled", body, links.orderPath(order.orderId()),
                        InAppReference.ORDER, order.orderId())
                .build());
    }

    @Override
    public void sendRefundIssued(Recipient recipient, OrderRef order, String refundId, String amount) {
        String body = "We refunded " + amount + ". It can take 5-10 business days to show on your statement.";
        queue.enqueue(recipient, Message.of(NotificationTemplate.REFUND_ISSUED, "REFUND_ISSUED:" + refundId)
                .email("Refund for order " + order.orderNumber(), "email/refund-issued",
                        Map.of("orderNumber", order.orderNumber(), "amount", amount, "orderUrl", links.order(order.orderId())))
                .push("Refund issued", body, data("REFUND_ISSUED", "orderId", order.orderId()))
                .inApp("Refund for order " + order.orderNumber(), body, links.orderPath(order.orderId()),
                        InAppReference.ORDER, order.orderId())
                .build());
    }

    @Override
    public void sendIssueUpdate(Recipient recipient, OrderRef order, IssueUpdate update) {
        String outcome = switch (update.status()) {
            case "REFUND_APPROVED" -> "We approved a refund for the problem you reported.";
            case "RESHIP_APPROVED" -> "We are sending you replacement items for the problem you reported.";
            case "EXCHANGE_APPROVED" -> "We are sending you the size you asked for.";
            default -> "We have reviewed the problem you reported.";
        };
        Map<String, Object> variables = new HashMap<>(Map.of("orderNumber", order.orderNumber(), "outcome", outcome,
                "orderUrl", links.order(order.orderId())));
        variables.put("resolution", update.resolution());
        queue.enqueue(recipient, Message.of(NotificationTemplate.ISSUE_UPDATE, "ISSUE_UPDATE:" + update.issueId()
                        + ":" + update.status())
                .email("Update on your report for order " + order.orderNumber(), "email/issue-update", variables)
                .push("Update on your report", outcome, data("ISSUE_UPDATE", "orderId", order.orderId()))
                .inApp("Update on your report for " + order.orderNumber(), outcome, links.orderPath(order.orderId()),
                        InAppReference.ISSUE, update.issueId())
                .build());
    }

    // ---------------------------------------------------------------- catalog and engagement

    @Override
    public void sendBackInStock(Recipient recipient, BackInStock alert) {
        String item = alert.productName() + " (" + alert.variantName() + ")";
        String body = item + " is back in stock. Order soon; quantities are limited.";
        queue.enqueue(recipient, Message.of(NotificationTemplate.BACK_IN_STOCK, "BACK_IN_STOCK:" + alert.subscriptionId()
                        + ":" + alert.notifiedAt().toEpochMilli())
                .email(alert.productName() + " is back in stock", "email/back-in-stock",
                        Map.of("productName", alert.productName(), "variantName", alert.variantName(),
                                "productUrl", links.product(alert.slug())))
                .push("Back in stock", body, data("BACK_IN_STOCK", "productId", alert.productId()))
                .inApp(alert.productName() + " is back in stock", body, links.productPath(alert.slug()),
                        InAppReference.PRODUCT, alert.productId())
                .build());
    }

    @Override
    public void sendAbandonedCart(Recipient recipient, AbandonedCart cart) {
        String body = "You left " + cart.lines().size() + " item(s) in your cart. They are waiting for you.";
        queue.enqueue(recipient, Message.of(NotificationTemplate.ABANDONED_CART, "ABANDONED_CART:" + cart.cartId()
                        + ":" + cart.activityAt().toEpochMilli())
                .email("You left something in your " + brand() + " cart", "email/abandoned-cart",
                        Map.of("lines", cart.lines(), "cartUrl", links.cart()))
                .push("Still thinking it over?", body, Map.of("type", "ABANDONED_CART"))
                .build());
    }

    @Override
    public void sendReviewModerated(Recipient recipient, ReviewModeration moderation) {
        NotificationTemplate template = moderation.approved() ? NotificationTemplate.REVIEW_APPROVED
                : NotificationTemplate.REVIEW_REJECTED;
        String title = moderation.approved() ? "Your review is live" : "Your review was not published";
        String body = moderation.approved()
                ? "Thank you! Your review of " + moderation.productName() + " is now visible to other shoppers."
                : "Your review of " + moderation.productName() + " was not published: " + moderation.reason()
                        + " You can edit it and send it again.";
        queue.enqueue(recipient, Message.of(template, template + ":" + moderation.reviewId() + ":"
                        + moderation.moderatedAt().toEpochMilli())
                .push(title, body, data(template.name(), "productId", moderation.productId()))
                .inApp(title, body, links.productPath(moderation.slug()), InAppReference.REVIEW, moderation.reviewId())
                .build());
    }

    @Override
    public void sendSubscriptionBox(Recipient recipient, SubscriptionBoxReady box) {
        String title = "Your " + box.planName() + " box is ready";
        String body = box.couponCode() == null ? "The items are in your cart. Check out to get them."
                : "The items are in your cart. Use code " + box.couponCode() + " for " + box.discountPercent()
                + "% off by " + box.payBy() + ".";
        Map<String, Object> model = new java.util.HashMap<>();
        model.put("planName", box.planName());
        model.put("items", box.items());
        model.put("missing", box.missing());
        model.put("couponCode", box.couponCode() == null ? "" : box.couponCode());
        model.put("discountPercent", box.discountPercent());
        model.put("payBy", String.valueOf(box.payBy()));
        model.put("cartUrl", links.cart());
        queue.enqueue(recipient, Message.of(NotificationTemplate.SUBSCRIPTION_BOX, "SUBSCRIPTION_BOX:" + box.boxId())
                .email(title, "email/subscription-box", model)
                .push(title, body, data("SUBSCRIPTION_BOX", "boxId", box.boxId()))
                .inApp(title, body, links.cartPath(), InAppReference.CART, null)
                .build());
    }

    @Override
    public void sendReturnUpdate(Recipient recipient, ReturnUpdate update) {
        String title = switch (update.step()) {
            case "REQUESTED" -> "We got your return request";
            case "APPROVED" -> "Your return is approved";
            case "REJECTED" -> "About your return request";
            case "LABEL" -> "Your return label is ready";
            default -> "Your return is refunded";
        };
        Map<String, Object> model = new java.util.HashMap<>();
        model.put("title", title);
        model.put("message", update.message());
        model.put("note", update.note() == null ? "" : update.note());
        model.put("orderNumber", update.orderNumber());
        model.put("orderUrl", links.order(update.orderId()));
        queue.enqueue(recipient, Message.of(NotificationTemplate.RETURN_UPDATE, "RETURN:" + update.returnId() + ":"
                        + update.step())
                .email(title + " (order " + update.orderNumber() + ")", "email/return-update", model)
                .push(title, update.message(), data("RETURN_UPDATE", "orderId", update.orderId()))
                .inApp(title, update.message(), links.orderPath(update.orderId()), InAppReference.ORDER, update.orderId())
                .build());
    }

    @Override
    public void sendGiftCard(Recipient recipient, GiftCardDelivery card) {
        Map<String, Object> model = new java.util.HashMap<>();
        model.put("code", card.code());
        model.put("amount", card.amount());
        model.put("senderName", card.senderName() == null ? "" : card.senderName());
        model.put("message", card.message() == null ? "" : card.message());
        model.put("expiresOn", card.expiresAt() == null ? "" : card.expiresAt().toString().substring(0, 10));
        model.put("shopUrl", properties.storefrontUrl());
        String from = card.senderName() == null ? "You have" : card.senderName() + " sent you";
        queue.enqueue(recipient, Message.of(NotificationTemplate.GIFT_CARD, "GIFT_CARD:" + card.cardId())
                .email(from + " a " + card.amount() + " " + brand() + " gift card", "email/gift-card", model)
                .build());
    }

    @Override
    public void sendPriceDrop(Recipient recipient, PriceDrop alert) {
        String body = alert.productName() + " (" + alert.variantName() + ") is now " + alert.newPrice() + ", down from "
                + alert.oldPrice() + ".";
        queue.enqueue(recipient, Message.of(NotificationTemplate.PRICE_DROP, "PRICE_DROP:" + alert.alertId() + ":"
                        + alert.notifiedAt().toEpochMilli())
                .email("Price drop: " + alert.productName(), "email/price-drop",
                        Map.of("productName", alert.productName(), "variantName", alert.variantName(),
                                "oldPrice", alert.oldPrice(), "newPrice", alert.newPrice(),
                                "productUrl", links.product(alert.slug())))
                .push("Price drop", body, data("PRICE_DROP", "productId", alert.productId()))
                .inApp("Price drop: " + alert.productName(), body, links.productPath(alert.slug()),
                        InAppReference.PRODUCT, alert.productId())
                .build());
    }

    @Override
    public void sendQuestionAnswered(Recipient recipient, QuestionAnswered answer) {
        String title = "Your question was answered";
        String body = "We answered your question about " + answer.productName() + ".";
        queue.enqueue(recipient, Message.of(NotificationTemplate.QUESTION_ANSWERED, "QUESTION_ANSWERED:"
                        + answer.questionId() + ":" + answer.answeredAt().toEpochMilli())
                .push(title, body, data("QUESTION_ANSWERED", "productId", answer.productId()))
                .inApp(title, body, links.productPath(answer.slug()), InAppReference.PRODUCT, answer.productId())
                .build());
    }

    // ---------------------------------------------------------------- staff

    @Override
    public void sendOrderReviewAlert(Recipient recipient, OrderRef order, String reason, String eventKey) {
        queue.enqueue(recipient, Message.of(NotificationTemplate.ORDER_REVIEW_ALERT,
                        "ORDER_REVIEW_ALERT:" + eventKey + ":" + recipient.email().toLowerCase(Locale.ROOT))
                .email("Action needed: order " + order.orderNumber(), "email/order-review",
                        Map.of("orderNumber", order.orderNumber(), "reason", reason, "adminUrl", properties.adminConsoleUrl()))
                .build());
    }

    @Override
    public void sendInventoryAlert(Recipient recipient, InventoryAlert alert) {
        queue.enqueue(recipient, Message.of(NotificationTemplate.INVENTORY_ALERT,
                        "INVENTORY_ALERT:" + alert.date() + ":" + recipient.email().toLowerCase(Locale.ROOT))
                .email(brand() + " inventory alert: " + alert.lowStock().size() + " low stock, "
                                + alert.nearExpiry().size() + " near expiry", "email/inventory-alert",
                        Map.of("alert", alert, "adminUrl", properties.adminConsoleUrl()))
                .build());
    }

    private String brand() {
        return properties.brandName();
    }

    private static String key(String prefix, Long userId) {
        return userId == null ? null : prefix + ":" + userId;
    }

    private static Map<String, String> data(String type, String idName, String id) {
        return Map.of("type", type, idName, id);
    }
}
