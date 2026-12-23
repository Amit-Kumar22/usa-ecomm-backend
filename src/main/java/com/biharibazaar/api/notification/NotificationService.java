package com.biharibazaar.api.notification;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Messages to customers and staff. Each call queues the message for every channel the recipient allows
 * (email, push, SMS, the in-app inbox) in the caller's transaction, so it is sent only if that change
 * commits. A job delivers the queue and retries failures with backoff.
 *
 * <p>Calls for business events are deduplicated by the event's own id (order, parcel, refund, …), so an
 * event delivered twice still produces each message once. Arguments can carry secrets (codes, tokens);
 * they are stored encrypted and never logged.
 */
public interface NotificationService {

    // ---------------------------------------------------------------- account (email only)

    void sendEmailVerificationCode(Recipient recipient, String code, Duration validity);

    /**
     * The 6-digit code for signing in without a password (guest checkout).
     */
    void sendSignInCode(Recipient recipient, String code, Duration validity);

    void sendWelcome(Recipient recipient);

    void sendPasswordReset(Recipient recipient, String resetToken, Duration validity);

    void sendStaffInvitation(Recipient recipient, String inviteToken, Duration validity);

    void sendPasswordChanged(Recipient recipient);

    // ---------------------------------------------------------------- orders

    void sendOrderConfirmation(Recipient recipient, OrderEmail order);

    /**
     * @param payableUntil when the customer can still pay, or null when the order can no longer be paid
     */
    void sendPaymentFailed(Recipient recipient, OrderRef order, String paymentId, Instant payableUntil);

    void sendOrderShipped(Recipient recipient, OrderRef order, Parcel parcel);

    void sendOrderOutForDelivery(Recipient recipient, OrderRef order, Parcel parcel, Instant occurredAt);

    /**
     * @param products the parcel's products, each with a link to review it
     */
    void sendOrderDelivered(Recipient recipient, OrderRef order, String shipmentId, List<ReviewableProduct> products);

    /**
     * @param refundStarted true when the customer had paid
     */
    void sendOrderCancelled(Recipient recipient, OrderRef order, boolean refundStarted);

    void sendRefundIssued(Recipient recipient, OrderRef order, String refundId, String amount);

    void sendIssueUpdate(Recipient recipient, OrderRef order, IssueUpdate update);

    // ---------------------------------------------------------------- catalog and engagement

    void sendBackInStock(Recipient recipient, BackInStock alert);

    /**
     * Sends a gift card code to its recipient. The code is a secret: it is stored encrypted and never logged.
     */
    void sendGiftCard(Recipient recipient, GiftCardDelivery card);

    /** A return changed: requested, approved, rejected, label ready or refunded. */
    void sendReturnUpdate(Recipient recipient, ReturnUpdate update);

    /** A subscription box is in the customer's cart, waiting to be paid. */
    void sendSubscriptionBox(Recipient recipient, SubscriptionBoxReady box);

    /**
     * A product the customer watches got cheaper.
     */
    void sendPriceDrop(Recipient recipient, PriceDrop alert);

    /**
     * Marketing: sent only with marketing consent, and with an unsubscribe link.
     */
    void sendAbandonedCart(Recipient recipient, AbandonedCart cart);

    /**
     * The store answered the customer's product question.
     */
    void sendQuestionAnswered(Recipient recipient, QuestionAnswered answer);

    void sendReviewModerated(Recipient recipient, ReviewModeration moderation);

    // ---------------------------------------------------------------- staff

    /**
     * Tells an admin that an order needs attention.
     *
     * @param eventKey identifies the occurrence, so a repeated event does not alert twice
     */
    void sendOrderReviewAlert(Recipient recipient, OrderRef order, String reason, String eventKey);

    void sendInventoryAlert(Recipient recipient, InventoryAlert alert);

    /**
     * @param userId the recipient's account, or null for an address from configuration. Push, SMS, the
     *               inbox and marketing consent need it
     */
    record Recipient(String email, String name, Long userId) {

        public Recipient(String email, String name) {
            this(email, name, null);
        }
    }

    record OrderRef(String orderId, String orderNumber) {
    }

    /**
     * @param trackingUrl null when the courier has no tracking page for the parcel
     */
    record Parcel(String shipmentId, String carrier, String trackingNumber, String trackingUrl) {
    }

    record ReviewableProduct(String productId, String slug, String name) {
    }

    /**
     * @param status        REFUND_APPROVED, RESHIP_APPROVED, EXCHANGE_APPROVED or REJECTED
     * @param resolution    our answer as shown to the customer
     */
    record IssueUpdate(String issueId, String status, String resolution) {
    }

    record BackInStock(String subscriptionId, Instant notifiedAt, String productId, String slug, String productName,
                       String variantName) {
    }

    /**
     * @param activityAt the cart's last activity; one reminder is sent per period of inactivity
     */
    record AbandonedCart(String cartId, Instant activityAt, List<CartLine> lines) {
    }

    record CartLine(String name, int quantity, String price) {
    }

    /**
     * @param reason why it was rejected; null when approved
     */
    record ReviewModeration(String reviewId, String productId, String slug, String productName, boolean approved,
                            String reason, Instant moderatedAt) {
    }

    /**
     * @param step    REQUESTED, APPROVED, REJECTED, LABEL or REFUNDED
     * @param message one or two sentences for the customer
     */
    /**
     * @param couponCode null when the plan has no discount
     * @param missing    items that could not be added, e.g. out of stock
     */
    record SubscriptionBoxReady(String boxId, String planName, java.util.List<String> items,
                                java.util.List<String> missing, String couponCode, String discountPercent,
                                java.time.LocalDate payBy) {
    }

    record ReturnUpdate(String returnId, String orderId, String orderNumber, String step, String message, String note) {
    }

    record GiftCardDelivery(String cardId, String code, String amount, String senderName, String message,
                            Instant expiresAt) {
    }

    record PriceDrop(String alertId, Instant notifiedAt, String productId, String slug, String productName,
                     String variantName, String oldPrice, String newPrice) {
    }

    record QuestionAnswered(String questionId, String productId, String slug, String productName, Instant answeredAt) {
    }
}
