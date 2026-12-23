package com.biharibazaar.api.subscription.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;

import java.time.Instant;

@Getter
@Entity
@Table(name = "subscription_settings")
public class SubscriptionSettings {

    public static final long ID = 1L;

    @Id
    private Long id;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    @Column(name = "pay_within_days", nullable = false)
    private int payWithinDays;

    @Column(name = "max_active_per_customer", nullable = false)
    private int maxActivePerCustomer;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by", length = 64)
    private String updatedBy;

    @Version
    private long version;

    protected SubscriptionSettings() {
    }

    public void update(boolean enabled, int payWithinDays, int maxActivePerCustomer, String staffId, Instant now) {
        this.enabled = enabled;
        this.payWithinDays = payWithinDays;
        this.maxActivePerCustomer = maxActivePerCustomer;
        this.updatedBy = staffId;
        this.updatedAt = now;
    }
}
