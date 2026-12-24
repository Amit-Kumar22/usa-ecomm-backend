package com.biharibazaar.api.user.verification;

/**
 * The address-check service could not answer. {@code backOff} asks callers to stop calling for a short while (quota, outage).
 */
public class AddressCheckUnavailableException extends RuntimeException {

    private final boolean backOff;

    public AddressCheckUnavailableException(String message, boolean backOff) {
        super(message);
        this.backOff = backOff;
    }

    public boolean backOff() {
        return backOff;
    }
}
