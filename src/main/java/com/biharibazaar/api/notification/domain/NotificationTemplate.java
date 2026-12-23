package com.biharibazaar.api.notification.domain;

import lombok.Getter;

/**
 * Every message the platform sends. The stored name must not change.
 */
@Getter
public enum NotificationTemplate {
    EMAIL_VERIFICATION(NotificationCategory.TRANSACTIONAL),
    SIGN_IN_CODE(NotificationCategory.TRANSACTIONAL),
    GIFT_CARD(NotificationCategory.TRANSACTIONAL),
    RETURN_UPDATE(NotificationCategory.TRANSACTIONAL),
    SUBSCRIPTION_BOX(NotificationCategory.TRANSACTIONAL),
    WELCOME(NotificationCategory.TRANSACTIONAL),
    PASSWORD_RESET(NotificationCategory.TRANSACTIONAL),
    PASSWORD_CHANGED(NotificationCategory.TRANSACTIONAL),
    STAFF_INVITATION(NotificationCategory.TRANSACTIONAL),
    ORDER_CONFIRMED(NotificationCategory.TRANSACTIONAL),
    PAYMENT_FAILED(NotificationCategory.TRANSACTIONAL),
    ORDER_SHIPPED(NotificationCategory.TRANSACTIONAL),
    ORDER_OUT_FOR_DELIVERY(NotificationCategory.TRANSACTIONAL),
    ORDER_DELIVERED(NotificationCategory.TRANSACTIONAL),
    ORDER_CANCELLED(NotificationCategory.TRANSACTIONAL),
    REFUND_ISSUED(NotificationCategory.TRANSACTIONAL),
    ISSUE_UPDATE(NotificationCategory.TRANSACTIONAL),
    BACK_IN_STOCK(NotificationCategory.TRANSACTIONAL),
    PRICE_DROP(NotificationCategory.TRANSACTIONAL),
    REVIEW_APPROVED(NotificationCategory.TRANSACTIONAL),
    REVIEW_REJECTED(NotificationCategory.TRANSACTIONAL),
    QUESTION_ANSWERED(NotificationCategory.TRANSACTIONAL),
    ABANDONED_CART(NotificationCategory.MARKETING),
    ORDER_REVIEW_ALERT(NotificationCategory.STAFF),
    INVENTORY_ALERT(NotificationCategory.STAFF);

    private final NotificationCategory category;

    NotificationTemplate(NotificationCategory category) {
        this.category = category;
    }
}
