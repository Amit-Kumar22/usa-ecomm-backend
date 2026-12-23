package com.biharibazaar.api.subscription.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import lombok.Getter;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

@Getter
@AuditTrail
@Entity
@Table(name = "subscription_plans")
public class SubscriptionPlan extends BaseEntity {

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "slug", nullable = false, length = 140)
    private String slug;

    @Column(name = "description", length = 2000)
    private String description;

    @Column(name = "image_url", length = 500)
    private String imageUrl;

    @Column(name = "interval_days", nullable = false)
    private int intervalDays;

    @Column(name = "discount_percent", nullable = false, precision = 5, scale = 2)
    private BigDecimal discountPercent;

    @Column(name = "active", nullable = false)
    private boolean active;

    /** Variant id to quantity. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "subscription_plan_items", joinColumns = @JoinColumn(name = "plan_id"))
    @MapKeyColumn(name = "variant_id")
    @Column(name = "quantity", nullable = false)
    private Map<Long, Integer> items = new LinkedHashMap<>();

    protected SubscriptionPlan() {
    }

    public SubscriptionPlan(String slug) {
        this.slug = slug;
    }

    public void update(String name, String description, String imageUrl, int intervalDays, BigDecimal discountPercent,
                       boolean active, Map<Long, Integer> items) {
        this.name = name;
        this.description = description;
        this.imageUrl = imageUrl;
        this.intervalDays = intervalDays;
        this.discountPercent = discountPercent;
        this.active = active;
        this.items.clear();
        this.items.putAll(items);
    }
}
