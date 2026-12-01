package com.biharibazaar.api.shipping.domain;

import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Objects;

/**
 * One step on a parcel's journey, shown to the customer.
 */
@Getter
@Entity
@Immutable
@Table(name = "shipment_events")
public class ShipmentEvent extends BaseEntity {

    @Column(name = "shipment_id", nullable = false, updatable = false)
    private Long shipmentId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 24, updatable = false)
    private ShipmentStatus status;

    @Column(name = "description", nullable = false, length = 255, updatable = false)
    private String description;

    @Column(name = "location", length = 120, updatable = false)
    private String location;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(name = "recorded_by", nullable = false, length = 64, updatable = false)
    private String recordedBy;

    protected ShipmentEvent() {
        // Required by JPA.
    }

    public ShipmentEvent(Long shipmentId, ShipmentStatus status, String description, String location, Instant occurredAt,
                         String recordedBy) {
        this.shipmentId = Objects.requireNonNull(shipmentId);
        this.status = Objects.requireNonNull(status);
        this.description = Objects.requireNonNull(description);
        this.location = location;
        this.occurredAt = Objects.requireNonNull(occurredAt);
        this.recordedBy = Objects.requireNonNull(recordedBy);
    }
}
