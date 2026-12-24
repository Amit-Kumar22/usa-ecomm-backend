package com.biharibazaar.api.user.verification;

import java.util.List;
import java.util.Optional;

/**
 * The parts of the USPS Addresses 3.0 API the shop uses.
 */
public interface UspsGateway {

    boolean isConfigured();

    /**
     * @return the standardised address, or {@code found=false} when USPS does not know it
     * @throws UspsUnavailableException when USPS cannot answer
     */
    Result standardize(Query query);

    /**
     * @throws UspsUnavailableException when USPS cannot answer
     */
    Optional<CityState> cityState(String zip5);

    /**
     * Gets a fresh access token, to test the credentials.
     *
     * @throws UspsUnavailableException when it fails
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
     * @param dpv USPS delivery point confirmation: Y (known), D (needs a unit), S (unknown unit), N (unknown)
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
