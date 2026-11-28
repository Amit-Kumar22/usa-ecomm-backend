package com.biharibazaar.api.user.service;

/**
 * Validates and normalises a US delivery address before it is stored.
 *
 * <p>The current implementation ({@link StrictFormatAddressValidationService}) checks format and
 * deliverability rules locally. A carrier-backed implementation (e.g. the shipping provider's address
 * validation API) can replace it without touching callers.
 */
public interface AddressValidationService {

    AddressValidationResult validate(AddressCandidate candidate);
}
