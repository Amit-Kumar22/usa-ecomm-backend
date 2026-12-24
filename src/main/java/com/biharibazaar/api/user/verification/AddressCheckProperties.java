package com.biharibazaar.api.user.verification;

import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Which address-check service to use. AUTO picks USPS when its credentials are set, otherwise Smarty, otherwise
 * none. Whether addresses are checked at all is an admin setting.
 */
@Validated
@ConfigurationProperties(prefix = "app.address-check")
public record AddressCheckProperties(@NotNull Provider provider) {

    public enum Provider {
        AUTO, USPS, SMARTY, NONE
    }
}
