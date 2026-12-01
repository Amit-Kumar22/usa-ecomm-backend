package com.biharibazaar.api.notification;

import java.time.Duration;

/**
 * Transactional messages to users. Implementations deliver asynchronously and never throw to the
 * caller: a failed delivery is logged and must not fail the business operation. Callers invoke these
 * methods after their transaction commits (see {@link com.biharibazaar.api.common.tx.AfterCommit}).
 *
 * <p>Arguments carry secrets (codes, tokens). Implementations must not log them.
 */
public interface NotificationService {

    void sendEmailVerificationCode(Recipient recipient, String code, Duration validity);

    void sendWelcome(Recipient recipient);

    void sendPasswordReset(Recipient recipient, String resetToken, Duration validity);

    void sendStaffInvitation(Recipient recipient, String inviteToken, Duration validity);

    void sendPasswordChanged(Recipient recipient);

    void sendOrderConfirmation(Recipient recipient, OrderEmail order);

    /**
     * @param trackingUrl null when the courier has no tracking page for the parcel
     */
    void sendOrderShipped(Recipient recipient, String orderNumber, String carrier, String trackingNumber, String trackingUrl);

    void sendOrderDelivered(Recipient recipient, String orderNumber);

    /**
     * @param refundStarted true when the customer had paid
     */
    void sendOrderCancelled(Recipient recipient, String orderNumber, boolean refundStarted);

    void sendRefundIssued(Recipient recipient, String orderNumber, String amount);

    /**
     * Tells an admin that an order needs attention.
     */
    void sendOrderReviewAlert(Recipient recipient, String orderNumber, String reason);

    void sendInventoryAlert(Recipient recipient, InventoryAlert alert);

    record Recipient(String email, String name) {
    }
}
