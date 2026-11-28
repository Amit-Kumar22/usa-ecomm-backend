package com.biharibazaar.api.user.service;

import com.biharibazaar.api.user.domain.AddressType;

/**
 * Raw address input to validate and normalise.
 */
public record AddressCandidate(
        AddressType addressType,
        String fullName,
        String phone,
        String line1,
        String line2,
        String city,
        String state,
        String zip
) {
}
