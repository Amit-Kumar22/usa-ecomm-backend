package com.biharibazaar.api.notification.dto;

import com.biharibazaar.api.notification.domain.DevicePlatform;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "Device", description = "A registered app installation. The token itself is never returned.")
public record DeviceResponse(String deviceId, DevicePlatform platform, String appVersion, Instant lastSeenAt,
                             @Schema(description = "False while push is not configured on the server; tokens are kept")
                             boolean pushEnabled) {
}
