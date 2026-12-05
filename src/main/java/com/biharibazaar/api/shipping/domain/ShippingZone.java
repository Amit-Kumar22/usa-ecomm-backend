package com.biharibazaar.api.shipping.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.Collections;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * A group of US states that share one rate table. A state belongs to at most one zone.
 */
@Getter
@AuditTrail
@Entity
@Table(name = "shipping_zones")
public class ShippingZone extends BaseEntity {

    @Column(name = "code", nullable = false, length = 32, updatable = false)
    private String code;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "active", nullable = false)
    private boolean active;

    @ElementCollection
    @CollectionTable(name = "shipping_zone_states", joinColumns = @JoinColumn(name = "zone_id"))
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "state_code", nullable = false, length = 2)
    private Set<String> states = new TreeSet<>();

    protected ShippingZone() {
        // Required by JPA.
    }

    public ShippingZone(String code) {
        this.code = Objects.requireNonNull(code);
    }

    public void update(String newName, boolean newActive, Set<String> newStates) {
        this.name = Objects.requireNonNull(newName);
        this.active = newActive;
        this.states.retainAll(newStates);
        this.states.addAll(newStates);
    }

    public Set<String> getStates() {
        return Collections.unmodifiableSet(states);
    }
}
