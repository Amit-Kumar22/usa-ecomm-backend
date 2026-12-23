package com.biharibazaar.api.preorder.domain;

import com.biharibazaar.api.audit.AuditTrail;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;
import java.time.LocalDate;

@Getter
@AuditTrail
@Entity
@Table(name = "variant_preorders")
@EntityListeners(AuditingEntityListener.class)
public class VariantPreorder {

    @Id
    @Column(name = "variant_id")
    private Long variantId;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    @Column(name = "ships_on")
    private LocalDate shipsOn;

    @Column(name = "max_quantity", nullable = false)
    private int maxQuantity;

    @Column(name = "note", length = 300)
    private String note;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @CreatedBy
    @Column(name = "created_by", length = 64, updatable = false)
    private String createdBy;

    @LastModifiedBy
    @Column(name = "updated_by", length = 64)
    private String updatedBy;

    @Version
    private long version;

    protected VariantPreorder() {
    }

    public VariantPreorder(Long variantId) {
        this.variantId = variantId;
    }

    public void update(boolean enabled, LocalDate shipsOn, int maxQuantity, String note) {
        this.enabled = enabled;
        this.shipsOn = shipsOn;
        this.maxQuantity = maxQuantity;
        this.note = note;
    }
}
