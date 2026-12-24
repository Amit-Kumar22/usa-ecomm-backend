package com.biharibazaar.api.order.domain;

import com.biharibazaar.api.user.domain.Address;
import jakarta.persistence.Column;
import com.biharibazaar.api.user.domain.AddressCheckStatus;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import jakarta.persistence.Embeddable;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * The delivery address as it was when the order was placed.
 */
@Getter
@Embeddable
public class ShippingAddress {

    @Column(name = "ship_full_name", nullable = false, updatable = false, length = 120)
    private String fullName;

    @Column(name = "ship_phone", nullable = false, updatable = false, length = 16)
    private String phone;

    @Column(name = "ship_line1", nullable = false, updatable = false, length = 100)
    private String line1;

    @Column(name = "ship_line2", updatable = false, length = 100)
    private String line2;

    @Column(name = "ship_city", nullable = false, updatable = false, length = 64)
    private String city;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "ship_state_code", nullable = false, updatable = false, length = 2)
    private String stateCode;

    @Column(name = "ship_zip", nullable = false, updatable = false, length = 10)
    private String zip;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "ship_country_code", nullable = false, updatable = false, length = 2)
    private String countryCode;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "ship_verification", updatable = false, length = 16)
    private AddressCheckStatus verificationStatus;

    protected ShippingAddress() {
        // Required by JPA.
    }

    public static ShippingAddress copyOf(Address address) {
        ShippingAddress copy = new ShippingAddress();
        copy.fullName = address.getFullName();
        copy.phone = address.getPhone();
        copy.line1 = address.getLine1();
        copy.line2 = address.getLine2();
        copy.city = address.getCity();
        copy.stateCode = address.getStateCode();
        copy.zip = address.getZip();
        copy.countryCode = address.getCountryCode();
        copy.verificationStatus = address.getVerificationStatus();
        return copy;
    }
}
