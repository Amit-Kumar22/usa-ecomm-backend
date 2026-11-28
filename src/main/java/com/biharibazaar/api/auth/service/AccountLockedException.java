package com.biharibazaar.api.auth.service;

import com.biharibazaar.api.common.error.ApiException;
import com.biharibazaar.api.common.error.ErrorCode;

import java.time.Duration;

/**
 * Too many wrong passwords; sign-in is refused until the lock expires. Maps to 423 with Retry-After.
 */
public class AccountLockedException extends ApiException {

    public AccountLockedException(Duration remaining) {
        super(ErrorCode.ACCOUNT_LOCKED,
                "Too many failed sign-in attempts. Try again in " + Math.max(1, remaining.toMinutes() + 1) + " minutes.",
                remaining);
    }
}
