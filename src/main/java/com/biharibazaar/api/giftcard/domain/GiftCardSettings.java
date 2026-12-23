package com.biharibazaar.api.giftcard.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;

import java.time.Instant;

@Getter
@Entity
@Table(name = "gift_card_settings")
public class GiftCardSettings {

    public static final long ID = 1L;

    @Id
    private Long id;

    @Column(name = "purchase_enabled", nullable = false)
    private boolean purchaseEnabled;

    @Column(name = "min_amount_minor", nullable = false)
    private long minAmountMinor;

    @Column(name = "max_amount_minor", nullable = false)
    private long maxAmountMinor;

    @Column(name = "preset_amounts", nullable = false, length = 100)
    private String presetAmounts;

    @Column(name = "validity_days")
    private Integer validityDays;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by", length = 64)
    private String updatedBy;

    @Version
    private long version;

    protected GiftCardSettings() {
    }

    public void update(boolean purchaseEnabled, long minAmountMinor, long maxAmountMinor, String presetAmounts,
                       Integer validityDays, String staffId, Instant now) {
        this.purchaseEnabled = purchaseEnabled;
        this.minAmountMinor = minAmountMinor;
        this.maxAmountMinor = maxAmountMinor;
        this.presetAmounts = presetAmounts;
        this.validityDays = validityDays;
        this.updatedBy = staffId;
        this.updatedAt = now;
    }
}
