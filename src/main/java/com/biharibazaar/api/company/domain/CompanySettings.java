package com.biharibazaar.api.company.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.company.dto.CompanySettingsRequest;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.ArrayList;
import java.util.List;

/**
 * The exporter's details, printed on invoices and customs documents. There is at most one row.
 */
@Getter
@AuditTrail
@Entity
@Table(name = "company_settings")
public class CompanySettings extends BaseEntity {

    @Column(name = "singleton", nullable = false, updatable = false)
    private int singleton = 1;

    @Column(name = "legal_name", nullable = false, length = 160)
    private String legalName;

    @Column(name = "address_line1", nullable = false, length = 120)
    private String addressLine1;

    @Column(name = "address_line2", length = 120)
    private String addressLine2;

    @Column(name = "city", nullable = false, length = 64)
    private String city;

    @Column(name = "state", nullable = false, length = 64)
    private String state;

    @Column(name = "postal_code", nullable = false, length = 12)
    private String postalCode;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    @Column(name = "phone", nullable = false, length = 16)
    private String phone;

    @Column(name = "email", nullable = false, length = 254)
    private String email;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "iec", length = 10)
    private String iec;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "gstin", length = 15)
    private String gstin;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "fssai_license_no", length = 14)
    private String fssaiLicenseNo;

    @Column(name = "fda_registration_no", length = 20)
    private String fdaRegistrationNo;

    public CompanySettings() {
        // Filled by update(); also required by JPA.
    }

    public void update(CompanySettingsRequest request) {
        this.legalName = request.legalName().strip();
        this.addressLine1 = request.addressLine1().strip();
        this.addressLine2 = blankToNull(request.addressLine2());
        this.city = request.city().strip();
        this.state = request.state().strip();
        this.postalCode = request.postalCode().strip();
        this.countryCode = request.countryCode();
        this.phone = request.phone();
        this.email = request.email().strip();
        this.iec = blankToNull(request.iec());
        this.gstin = blankToNull(request.gstin());
        this.fssaiLicenseNo = blankToNull(request.fssaiLicenseNo());
        this.fdaRegistrationNo = blankToNull(request.fdaRegistrationNo());
    }

    /**
     * Names of the numbers that customs documents need but that are not filled in.
     */
    public List<String> missingForExport() {
        List<String> missing = new ArrayList<>();
        if (iec == null) {
            missing.add("iec");
        }
        if (gstin == null) {
            missing.add("gstin");
        }
        if (fssaiLicenseNo == null) {
            missing.add("fssaiLicenseNo");
        }
        if (fdaRegistrationNo == null) {
            missing.add("fdaRegistrationNo");
        }
        return missing;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
