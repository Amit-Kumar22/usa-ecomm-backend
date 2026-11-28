package com.biharibazaar.api.common.error;

/**
 * One entry of the {@code fieldErrors} array in a validation problem. The rejected value is
 * deliberately not echoed back, because it may be a password or card detail.
 *
 * @param field   property path, e.g. {@code shippingAddress.postalCode}
 * @param message human-readable reason
 * @param code    constraint name, e.g. {@code NotBlank}, for client-side mapping
 */
public record FieldErrorItem(String field, String message, String code) {
}
