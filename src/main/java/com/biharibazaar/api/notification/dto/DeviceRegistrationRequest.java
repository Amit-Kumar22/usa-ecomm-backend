package com.biharibazaar.api.notification.dto;

import com.biharibazaar.api.notification.domain.DevicePlatform;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(name = "DeviceRegistrationRequest")
public record DeviceRegistrationRequest(
        @Schema(description = "Firebase Cloud Messaging registration token of this app installation")
        @NotBlank @Size(max = 1024) @Pattern(regexp = "[A-Za-z0-9_:\\-.]+", message = "is not a push token") String token,
        @Schema(example = "ANDROID") @NotNull DevicePlatform platform,
        @Schema(example = "1.4.0") @Size(max = 32) String appVersion
) {
}
