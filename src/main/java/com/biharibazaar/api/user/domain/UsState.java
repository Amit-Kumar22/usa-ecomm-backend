package com.biharibazaar.api.user.domain;

import com.biharibazaar.api.audit.AuditTrail;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Read-only lookup of USPS state, district, territory and military codes, seeded by Flyway.
 */
@Getter
@AuditTrail
@Entity
@Immutable
@Table(name = "us_states")
public class UsState {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "code", length = 2)
    private String code;

    @Column(name = "name", nullable = false, length = 64)
    private String name;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "category", nullable = false, length = 16)
    private Category category;

    @Column(name = "shippable", nullable = false)
    private boolean shippable;

    protected UsState() {
        // Required by JPA.
    }

    public enum Category {
        STATE,
        DISTRICT,
        TERRITORY,
        MILITARY
    }
}
