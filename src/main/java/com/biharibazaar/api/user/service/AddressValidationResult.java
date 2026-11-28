package com.biharibazaar.api.user.service;

import com.biharibazaar.api.common.error.FieldErrorItem;
import com.biharibazaar.api.user.domain.Address;

import java.util.List;

/**
 * Outcome of address validation: the normalised address when valid, otherwise per-field problems.
 */
public record AddressValidationResult(Address.AddressDetails normalized, List<FieldErrorItem> errors) {

    public static AddressValidationResult valid(Address.AddressDetails normalized) {
        return new AddressValidationResult(normalized, List.of());
    }

    public static AddressValidationResult invalid(List<FieldErrorItem> errors) {
        return new AddressValidationResult(null, List.copyOf(errors));
    }

    public boolean isValid() {
        return errors.isEmpty();
    }
}
