package com.biharibazaar.api.inventory.domain;

import com.biharibazaar.api.audit.AuditTrail;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;

@Getter
@AuditTrail
@Entity
@Table(name = "variant_inventory_settings")
@jakarta.persistence.EntityListeners(AuditingEntityListener.class)
public class VariantInventorySetting {

    @Id
    @Column(name = "variant_id")
    private Long variantId;

    @Column(name = "low_stock_threshold", nullable = false)
    private int lowStockThreshold;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @LastModifiedBy
    @Column(name = "updated_by", length = 64)
    private String updatedBy;

    protected VariantInventorySetting() {
        // Required by JPA.
    }

    public VariantInventorySetting(Long variantId, int lowStockThreshold) {
        this.variantId = variantId;
        this.lowStockThreshold = lowStockThreshold;
    }

    public void setLowStockThreshold(int lowStockThreshold) {
        this.lowStockThreshold = lowStockThreshold;
    }
}
