package com.biharibazaar.api.notification.service;

import com.biharibazaar.api.common.crypto.Sha256;
import com.biharibazaar.api.notification.domain.DeviceToken;
import com.biharibazaar.api.notification.dto.DeviceRegistrationRequest;
import com.biharibazaar.api.notification.dto.DeviceResponse;
import com.biharibazaar.api.notification.dto.DeviceUnregisterRequest;
import com.biharibazaar.api.notification.push.PushSender;
import com.biharibazaar.api.notification.repository.DeviceTokenRepository;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.service.UserLookup;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class DeviceServiceImpl implements DeviceService {

    /**
     * Older installations beyond this are forgotten; their tokens have usually expired anyway.
     */
    static final int MAX_DEVICES_PER_USER = 10;

    private final DeviceTokenRepository repository;
    private final UserLookup userLookup;
    private final PushSender pushSender;
    private final Clock clock;

    @Override
    @Transactional
    public DeviceResponse register(String userPublicId, DeviceRegistrationRequest request) {
        User user = userLookup.requireActiveCaller(userPublicId);
        String token = request.token().strip();
        String hash = Sha256.hex(token);
        String appVersion = request.appVersion() == null || request.appVersion().isBlank() ? null : request.appVersion().strip();
        Instant now = Instant.now(clock);
        repository.insertIfAbsent(UUID.randomUUID().toString(), user.getId(), token, hash, request.platform().name(),
                appVersion, now, user.getPublicId());
        DeviceToken device = repository.findByTokenHashForUpdate(hash).orElseThrow();
        if (!device.getUserId().equals(user.getId())) {
            log.info("A push token moved to user {}", user.getPublicId());
        }
        device.refresh(user.getId(), request.platform(), appVersion, now);
        repository.flush();
        List<DeviceToken> devices = repository.findByUserIdOrderByLastSeenAtDesc(user.getId());
        if (devices.size() > MAX_DEVICES_PER_USER) {
            repository.deleteAll(devices.subList(MAX_DEVICES_PER_USER, devices.size()));
        }
        return new DeviceResponse(device.getPublicId(), device.getPlatform(), device.getAppVersion(), device.getLastSeenAt(),
                pushSender.isEnabled());
    }

    @Override
    @Transactional
    public void unregister(String userPublicId, DeviceUnregisterRequest request) {
        User user = userLookup.requireActiveCaller(userPublicId);
        repository.deleteByTokenHashAndUserId(Sha256.hex(request.token().strip()), user.getId());
    }
}
