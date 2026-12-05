package com.biharibazaar.api.notification.domain;

import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Objects;

/**
 * An entry under the bell icon of the website and the app.
 */
@Getter
@Entity
@Table(name = "in_app_notifications")
public class InAppNotification extends BaseEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "template", nullable = false, length = 40, updatable = false)
    private NotificationTemplate template;

    @Column(name = "title", nullable = false, length = 160, updatable = false)
    private String title;

    @Column(name = "body", nullable = false, length = 500, updatable = false)
    private String body;

    @Column(name = "link", length = 500, updatable = false)
    private String link;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "reference_type", length = 16, updatable = false)
    private InAppReference referenceType;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "reference_id", length = 36, updatable = false)
    private String referenceId;

    @Column(name = "dedup_key", length = 191, updatable = false)
    private String dedupKey;

    @Column(name = "read_at")
    private Instant readAt;

    protected InAppNotification() {
        // Required by JPA.
    }

    public InAppNotification(Long userId, NotificationTemplate template, String title, String body, String link,
                             InAppReference referenceType, String referenceId, String dedupKey) {
        this.userId = Objects.requireNonNull(userId);
        this.template = Objects.requireNonNull(template);
        this.title = cut(Objects.requireNonNull(title), 160);
        this.body = cut(Objects.requireNonNull(body), 500);
        this.link = link == null ? null : cut(link, 500);
        this.referenceType = referenceType;
        this.referenceId = referenceId;
        this.dedupKey = dedupKey;
    }

    public boolean isRead() {
        return readAt != null;
    }

    public void markRead(Instant now) {
        if (readAt == null) {
            readAt = now;
        }
    }

    private static String cut(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max - 1) + "…";
    }
}
