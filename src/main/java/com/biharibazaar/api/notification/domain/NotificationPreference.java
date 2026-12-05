package com.biharibazaar.api.notification.domain;

import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;

import java.time.Instant;
import java.util.Objects;

/**
 * Push and SMS choices of one customer. Marketing email consent is kept on the user, where it was
 * recorded at sign-up.
 */
@Getter
@Entity
@Table(name = "notification_preferences")
public class NotificationPreference extends BaseEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(name = "push_order_updates", nullable = false)
    private boolean pushOrderUpdates = true;

    @Column(name = "push_marketing", nullable = false)
    private boolean pushMarketing;

    @Column(name = "sms_order_updates", nullable = false)
    private boolean smsOrderUpdates;

    @Column(name = "sms_consent_at")
    private Instant smsConsentAt;

    protected NotificationPreference() {
        // Required by JPA.
    }

    public NotificationPreference(Long userId) {
        this.userId = Objects.requireNonNull(userId);
    }

    /**
     * The defaults for a customer who never changed anything.
     */
    public static NotificationPreference defaults(Long userId) {
        return new NotificationPreference(userId);
    }

    public void update(boolean newPushOrderUpdates, boolean newPushMarketing, boolean newSmsOrderUpdates, Instant now) {
        if (newSmsOrderUpdates && !smsOrderUpdates) {
            smsConsentAt = now;
        }
        this.pushOrderUpdates = newPushOrderUpdates;
        this.pushMarketing = newPushMarketing;
        this.smsOrderUpdates = newSmsOrderUpdates;
    }

    public boolean allowsPush(NotificationCategory category) {
        return switch (category) {
            case TRANSACTIONAL -> pushOrderUpdates;
            case MARKETING -> pushMarketing;
            case STAFF -> false;
        };
    }

    public boolean allowsSms(NotificationCategory category) {
        return category == NotificationCategory.TRANSACTIONAL && smsOrderUpdates;
    }
}
