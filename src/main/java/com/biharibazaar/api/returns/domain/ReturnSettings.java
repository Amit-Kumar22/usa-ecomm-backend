package com.biharibazaar.api.returns.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.Instant;

@Getter
@Entity
@Table(name = "return_settings")
public class ReturnSettings {

    public static final long ID = 1L;

    @Id
    private Long id;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    @Column(name = "window_days", nullable = false)
    private int windowDays;

    @Column(name = "apparel_returnable", nullable = false)
    private boolean apparelReturnable;

    @Column(name = "food_returnable", nullable = false)
    private boolean foodReturnable;

    @Column(name = "customer_pays_return_shipping", nullable = false)
    private boolean customerPaysReturnShipping;

    @Column(name = "return_shipping_fee_minor", nullable = false)
    private long returnShippingFeeMinor;

    @Column(name = "restocking_fee_percent", nullable = false, precision = 5, scale = 2)
    private BigDecimal restockingFeePercent;

    @Column(name = "store_credit_allowed", nullable = false)
    private boolean storeCreditAllowed;

    @Column(name = "instructions", length = 2000)
    private String instructions;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by", length = 64)
    private String updatedBy;

    @Version
    private long version;

    protected ReturnSettings() {
    }

    public void update(Values v, String staffId, Instant now) {
        this.enabled = v.enabled();
        this.windowDays = v.windowDays();
        this.apparelReturnable = v.apparelReturnable();
        this.foodReturnable = v.foodReturnable();
        this.customerPaysReturnShipping = v.customerPaysReturnShipping();
        this.returnShippingFeeMinor = v.returnShippingFeeMinor();
        this.restockingFeePercent = v.restockingFeePercent();
        this.storeCreditAllowed = v.storeCreditAllowed();
        this.instructions = v.instructions();
        this.updatedBy = staffId;
        this.updatedAt = now;
    }

    public record Values(boolean enabled, int windowDays, boolean apparelReturnable, boolean foodReturnable,
                         boolean customerPaysReturnShipping, long returnShippingFeeMinor, BigDecimal restockingFeePercent,
                         boolean storeCreditAllowed, String instructions) {
    }
}
