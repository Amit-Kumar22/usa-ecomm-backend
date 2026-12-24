package com.biharibazaar.api.user.domain;

import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Objects;

/**
 * A US delivery address in a user's address book. Orders will copy the address at checkout, so
 * editing or deleting an address never changes past orders.
 */
@Getter
@Entity
@Table(name = "addresses")
public class Address extends BaseEntity {

    public static final String COUNTRY_US = "US";
    private static final String REDACTED = "[deleted]";

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "address_type", nullable = false, length = 16)
    private AddressType addressType;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(name = "phone", nullable = false, length = 16)
    private String phone;

    @Column(name = "line1", nullable = false, length = 100)
    private String line1;

    @Column(name = "line2", length = 100)
    private String line2;

    @Column(name = "city", nullable = false, length = 64)
    private String city;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "state_code", nullable = false, length = 2)
    private String stateCode;

    @Column(name = "zip", nullable = false, length = 10)
    private String zip;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode = COUNTRY_US;

    @Column(name = "is_default", nullable = false)
    private boolean defaultAddress;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "verification_status", nullable = false, length = 16)
    private AddressCheckStatus verificationStatus = AddressCheckStatus.NOT_CHECKED;

    @Column(name = "verification_checked_at")
    private Instant verificationCheckedAt;

    @Column(name = "verification_notes", length = 255)
    private String verificationNotes;

    protected Address() {
        // Required by JPA.
    }

    public Address(User user, AddressDetails details) {
        this.user = Objects.requireNonNull(user);
        apply(details);
    }

    public void update(AddressDetails details) {
        apply(details);
    }

    /**
     * Keeps the result of the USPS check of the current details.
     */
    public void recordCheck(AddressCheckStatus status, String notes, Instant now) {
        this.verificationStatus = Objects.requireNonNull(status);
        this.verificationCheckedAt = status == AddressCheckStatus.NOT_CHECKED ? null : now;
        this.verificationNotes = notes;
    }

    public void markDefault(boolean value) {
        this.defaultAddress = value;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public void softDelete(Instant now) {
        this.deletedAt = now;
        this.defaultAddress = false;
    }

    /**
     * Soft-deletes and overwrites personal fields when the owning account is deleted.
     */
    public void anonymise(Instant now) {
        softDelete(now);
        this.fullName = REDACTED;
        this.phone = REDACTED;
        this.line1 = REDACTED;
        this.line2 = null;
        this.verificationNotes = null;
    }

    private void apply(AddressDetails details) {
        this.addressType = details.addressType();
        this.fullName = details.fullName();
        this.phone = details.phone();
        this.line1 = details.line1();
        this.line2 = details.line2();
        this.city = details.city();
        this.stateCode = details.stateCode();
        this.zip = details.zip();
    }

    /**
     * Normalised, validated address fields.
     */
    public record AddressDetails(
            AddressType addressType,
            String fullName,
            String phone,
            String line1,
            String line2,
            String city,
            String stateCode,
            String zip
    ) {
    }
}
