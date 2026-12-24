package com.biharibazaar.api.user.domain;

import com.biharibazaar.api.audit.AuditTrail;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;

import java.time.Instant;

@Getter
@Entity
@AuditTrail
@Table(name = "address_verification_settings")
public class AddressVerificationSettings {

    public static final long ID = 1L;

    @Id
    private Long id;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    @Column(name = "require_deliverable", nullable = false)
    private boolean requireDeliverable;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by", length = 64)
    private String updatedBy;

    @Version
    private long version;

    protected AddressVerificationSettings() {
    }

    public void update(boolean enabled, boolean requireDeliverable, String staffId, Instant now) {
        this.enabled = enabled;
        this.requireDeliverable = requireDeliverable;
        this.updatedBy = staffId;
        this.updatedAt = now;
    }
}
