package com.biharibazaar.api.notification.service;

import com.biharibazaar.api.notification.repository.DeviceTokenRepository;
import com.biharibazaar.api.user.domain.UserAccessRevokedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Blocked and deleted accounts stop receiving push notifications at once.
 */
@Component
@RequiredArgsConstructor
public class DeviceRevocationListener {

    private final DeviceTokenRepository repository;

    @EventListener
    public void onAccessRevoked(UserAccessRevokedEvent event) {
        if (event.cause() != UserAccessRevokedEvent.Cause.ROLES_CHANGED) {
            repository.deleteByUserId(event.user().getId());
        }
    }
}
