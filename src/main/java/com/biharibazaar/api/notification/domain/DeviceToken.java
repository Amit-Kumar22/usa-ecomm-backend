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
 * A push registration token of one app installation. The token is a credential for sending to that
 * device, so it is never logged or returned.
 */
@Getter
@Entity
@Table(name = "device_tokens")
public class DeviceToken extends BaseEntity {

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "token", nullable = false, length = 1024, updatable = false)
    private String token;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "token_hash", nullable = false, length = 64, updatable = false)
    private String tokenHash;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "platform", nullable = false, length = 16)
    private DevicePlatform platform;

    @Column(name = "app_version", length = 32)
    private String appVersion;

    @Column(name = "last_seen_at", nullable = false)
    private Instant lastSeenAt;

    protected DeviceToken() {
        // Required by JPA.
    }

    public DeviceToken(Long userId, String token, String tokenHash, DevicePlatform platform, String appVersion, Instant now) {
        this.userId = Objects.requireNonNull(userId);
        this.token = Objects.requireNonNull(token);
        this.tokenHash = Objects.requireNonNull(tokenHash);
        this.platform = Objects.requireNonNull(platform);
        this.appVersion = appVersion;
        this.lastSeenAt = now;
    }

    /**
     * The app registered the token again, possibly after another user signed in on the same device.
     */
    public void refresh(Long newUserId, DevicePlatform newPlatform, String newAppVersion, Instant now) {
        this.userId = Objects.requireNonNull(newUserId);
        this.platform = Objects.requireNonNull(newPlatform);
        this.appVersion = newAppVersion;
        this.lastSeenAt = now;
    }
}
