package com.biharibazaar.api.segment.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;

@Getter
@AuditTrail
@Entity
@Table(name = "customer_segments")
public class CustomerSegment extends BaseEntity {

    @Column(name = "name", nullable = false, length = 80)
    private String name;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "min_orders")
    private Integer minOrders;

    @Column(name = "max_orders")
    private Integer maxOrders;

    @Column(name = "min_spend_minor")
    private Long minSpendMinor;

    @Column(name = "max_spend_minor")
    private Long maxSpendMinor;

    @Column(name = "ordered_within_days")
    private Integer orderedWithinDays;

    @Column(name = "not_ordered_for_days")
    private Integer notOrderedForDays;

    @Column(name = "joined_within_days")
    private Integer joinedWithinDays;

    @Column(name = "states", length = 200)
    private String states;

    @Column(name = "marketing_opt_in")
    private Boolean marketingOptIn;

    protected CustomerSegment() {
    }

    public CustomerSegment(String name, String description, SegmentRules rules) {
        update(name, description, rules);
    }

    public void update(String name, String description, SegmentRules rules) {
        this.name = name;
        this.description = description;
        this.minOrders = rules.minOrders();
        this.maxOrders = rules.maxOrders();
        this.minSpendMinor = rules.minSpendMinor();
        this.maxSpendMinor = rules.maxSpendMinor();
        this.orderedWithinDays = rules.orderedWithinDays();
        this.notOrderedForDays = rules.notOrderedForDays();
        this.joinedWithinDays = rules.joinedWithinDays();
        this.states = rules.states() == null || rules.states().isEmpty() ? null : String.join(",", rules.states());
        this.marketingOptIn = rules.marketingOptIn();
    }

    public SegmentRules rules() {
        return new SegmentRules(minOrders, maxOrders, minSpendMinor, maxSpendMinor, orderedWithinDays, notOrderedForDays,
                joinedWithinDays, states == null ? java.util.List.of() : java.util.List.of(states.split(",")),
                marketingOptIn);
    }
}
