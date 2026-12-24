package com.biharibazaar.api.user.verification;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.util.Optional;

@Slf4j
@Configuration(proxyBeanMethods = false)
public class AddressCheckConfig {

    @Bean
    public AddressGateway addressGateway(AddressCheckProperties properties, UspsProperties usps,
                                         SmartyProperties smarty, Clock clock) {
        AddressGateway gateway = switch (properties.provider()) {
            case NONE -> null;
            case USPS -> usps.isConfigured() ? new UspsClient(usps, clock) : null;
            case SMARTY -> smarty.isConfigured() ? new SmartyClient(smarty) : null;
            case AUTO -> usps.isConfigured() ? new UspsClient(usps, clock)
                    : smarty.isConfigured() ? new SmartyClient(smarty) : null;
        };
        if (gateway == null) {
            log.info("Address check service: none (set USPS_CLIENT_ID/USPS_CLIENT_SECRET or SMARTY_AUTH_ID/"
                    + "SMARTY_AUTH_TOKEN)");
            return new NoAddressGateway();
        }
        log.info("Address check service: {} ({})", gateway.providerName(), gateway.apiUrl());
        return gateway;
    }

    /** Used when no service is configured: the check stays off. */
    static final class NoAddressGateway implements AddressGateway {

        @Override
        public boolean isConfigured() {
            return false;
        }

        @Override
        public String providerName() {
            return null;
        }

        @Override
        public String apiUrl() {
            return null;
        }

        @Override
        public Result standardize(Query query) {
            throw new AddressCheckUnavailableException("No address check service is configured", false);
        }

        @Override
        public Optional<CityState> cityState(String zip5) {
            throw new AddressCheckUnavailableException("No address check service is configured", false);
        }

        @Override
        public void ping() {
            throw new AddressCheckUnavailableException("No address check service is configured", false);
        }
    }
}
