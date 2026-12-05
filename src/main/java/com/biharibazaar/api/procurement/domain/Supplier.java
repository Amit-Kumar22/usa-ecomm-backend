package com.biharibazaar.api.procurement.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

/**
 * A local Bihar producer or supplier (home kitchens, mills, makhana processors).
 */
@Getter
@AuditTrail
@Entity
@Table(name = "suppliers")
public class Supplier extends BaseEntity {

    @Column(name = "code", nullable = false, length = 32, updatable = false)
    private String code;

    @Column(name = "name", nullable = false, length = 160)
    private String name;

    @Column(name = "contact_person", length = 120)
    private String contactPerson;

    @Column(name = "phone", length = 16)
    private String phone;

    @Column(name = "email", length = 254)
    private String email;

    @Column(name = "address_line1", length = 120)
    private String addressLine1;

    @Column(name = "address_line2", length = 120)
    private String addressLine2;

    @Column(name = "city", length = 64)
    private String city;

    @Column(name = "district", length = 64)
    private String district;

    @Column(name = "state", length = 64)
    private String state;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "postal_code", length = 6)
    private String postalCode;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "gstin", length = 15)
    private String gstin;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "fssai_license_no", length = 14)
    private String fssaiLicenseNo;

    @Column(name = "fssai_valid_until")
    private LocalDate fssaiValidUntil;

    @Convert(converter = BankDetailsConverter.class)
    @Column(name = "bank_details", columnDefinition = "TEXT")
    private BankDetails bankDetails;

    @Column(name = "rating")
    private Integer rating;

    @Column(name = "notes", length = 1000)
    private String notes;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected Supplier() {
        // Required by JPA.
    }

    public Supplier(String code, SupplierDetails details) {
        this.code = Objects.requireNonNull(code);
        this.active = true;
        update(details);
    }

    public void update(SupplierDetails d) {
        this.name = Objects.requireNonNull(d.name());
        this.contactPerson = d.contactPerson();
        this.phone = d.phone();
        this.email = d.email();
        this.addressLine1 = d.addressLine1();
        this.addressLine2 = d.addressLine2();
        this.city = d.city();
        this.district = d.district();
        this.state = d.state();
        this.postalCode = d.postalCode();
        this.gstin = d.gstin();
        this.fssaiLicenseNo = d.fssaiLicenseNo();
        this.fssaiValidUntil = d.fssaiValidUntil();
        this.bankDetails = d.bankDetails();
        this.rating = d.rating();
        this.notes = d.notes();
        this.active = d.active();
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public void softDelete(Instant now) {
        this.deletedAt = now;
        this.active = false;
    }

    public record SupplierDetails(String name, String contactPerson, String phone, String email, String addressLine1,
                                  String addressLine2, String city, String district, String state, String postalCode,
                                  String gstin, String fssaiLicenseNo, LocalDate fssaiValidUntil, BankDetails bankDetails,
                                  Integer rating, String notes, boolean active) {
    }
}
