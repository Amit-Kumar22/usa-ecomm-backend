package com.biharibazaar.api.user.verification;

/**
 * USPS could not answer. {@code backOff} asks callers to stop calling for a short while (quota, outage).
 */
public class UspsUnavailableException extends RuntimeException {

    private final boolean backOff;

    public UspsUnavailableException(String message, boolean backOff) {
        super(message);
        this.backOff = backOff;
    }

    public boolean backOff() {
        return backOff;
    }
}
