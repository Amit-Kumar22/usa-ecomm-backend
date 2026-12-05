package com.biharibazaar.api.notification.service;

import com.biharibazaar.api.notification.dto.DeviceRegistrationRequest;
import com.biharibazaar.api.notification.dto.DeviceResponse;
import com.biharibazaar.api.notification.dto.DeviceUnregisterRequest;

/**
 * Push registration tokens of the customer's app installations.
 */
public interface DeviceService {

    /**
     * Registers the token for the caller. A token already registered to another account moves to the caller,
     * because only one person is signed in on a device at a time.
     */
    DeviceResponse register(String userPublicId, DeviceRegistrationRequest request);

    /**
     * Removes the caller's token, e.g. on sign-out. Unknown tokens are ignored.
     */
    void unregister(String userPublicId, DeviceUnregisterRequest request);
}
