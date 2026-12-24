package com.biharibazaar.api.user.verification;

import java.util.List;
import java.util.Optional;

/**
 * An address-check service backed by USPS data: the USPS Addresses 3.0 API, or Smarty for testing until the
 * business has USPS access.
 */
public interface AddressGateway {

    boolean isConfigured();

    /** Shown to admins, e.g. "USPS" or "Smarty"; null when none is configured. */
    String providerName();

    /** Base URL in use; null when none is configured. */
    String apiUrl();

    /**
     * @return the standardised address, or {@code found=false} when the address is unknown
     * @throws AddressCheckUnavailableException when the service cannot answer
     */
    Result standardize(Query query);

    /**
     * @throws AddressCheckUnavailableException when the service cannot answer
     */
    Optional<CityState> cityState(String zip5);

    /**
     * Checks the credentials where the service has a separate login step.
     *
     * @throws AddressCheckUnavailableException when it fails
     */
    void ping();

    record Query(String line1, String line2, String city, String state, String zip5) {
    }

    record StandardAddress(String line1, String line2, String city, String state, String zip5, String zip4) {

        public String zip() {
            return zip4 == null || zip4.isBlank() ? zip5 : zip5 + "-" + zip4;
        }
    }

    /**
     * @param dpv delivery point confirmation: Y (known), D (needs a unit), S (unknown unit), N (unknown)
     */
    record Result(boolean found, StandardAddress address, String dpv, boolean business, boolean vacant,
                  boolean privateMailbox, List<String> notes) {

        public static Result notFound() {
            return new Result(false, null, null, false, false, false, List.of());
        }
    }

    record CityState(String city, String state, String zip5) {
    }
}
