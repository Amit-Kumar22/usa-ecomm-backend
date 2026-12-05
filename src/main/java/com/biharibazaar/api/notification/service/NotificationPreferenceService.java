package com.biharibazaar.api.notification.service;

import com.biharibazaar.api.notification.dto.NotificationPreferencesRequest;
import com.biharibazaar.api.notification.dto.NotificationPreferencesResponse;

public interface NotificationPreferenceService {

    NotificationPreferencesResponse get(String userPublicId);

    NotificationPreferencesResponse update(String userPublicId, NotificationPreferencesRequest request);

    /**
     * Switches marketing email off for the owner of an unsubscribe link. Works without signing in, and
     * repeating it changes nothing.
     */
    void unsubscribe(String token);
}
