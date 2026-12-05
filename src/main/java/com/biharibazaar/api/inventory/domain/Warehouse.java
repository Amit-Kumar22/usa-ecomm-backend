package com.biharibazaar.api.inventory.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.ZoneId;
import java.util.Objects;

@Getter
@AuditTrail
@Entity
@Table(name = "warehouses")
public class Warehouse extends BaseEntity {

    @Column(name = "code", nullable = false, length = 32, updatable = false)
    private String code;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "type", nullable = false, length = 16)
    private WarehouseType type;

    @Column(name = "address_line1", length = 120)
    private String addressLine1;

    @Column(name = "address_line2", length = 120)
    private String addressLine2;

    @Column(name = "city", length = 64)
    private String city;

    @Column(name = "region", length = 64)
    private String region;

    @Column(name = "postal_code", length = 12)
    private String postalCode;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    @Column(name = "time_zone", nullable = false, length = 40)
    private String timeZone;

    @Column(name = "contact_name", length = 120)
    private String contactName;

    @Column(name = "contact_phone", length = 16)
    private String contactPhone;

    @Column(name = "contact_email", length = 254)
    private String contactEmail;

    @Column(name = "active", nullable = false)
    private boolean active;

    protected Warehouse() {
        // Required by JPA.
    }

    public Warehouse(String code, WarehouseType type, WarehouseDetails details) {
        this.code = Objects.requireNonNull(code);
        this.type = Objects.requireNonNull(type);
        this.active = true;
        update(details);
    }

    public void update(WarehouseDetails details) {
        this.name = Objects.requireNonNull(details.name());
        this.addressLine1 = details.addressLine1();
        this.addressLine2 = details.addressLine2();
        this.city = details.city();
        this.region = details.region();
        this.postalCode = details.postalCode();
        this.countryCode = Objects.requireNonNull(details.countryCode());
        this.timeZone = ZoneId.of(details.timeZone()).getId();
        this.contactName = details.contactName();
        this.contactPhone = details.contactPhone();
        this.contactEmail = details.contactEmail();
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public ZoneId zone() {
        return ZoneId.of(timeZone);
    }

    public record WarehouseDetails(String name, String addressLine1, String addressLine2, String city, String region,
                                   String postalCode, String countryCode, String timeZone, String contactName,
                                   String contactPhone, String contactEmail) {
    }
}
