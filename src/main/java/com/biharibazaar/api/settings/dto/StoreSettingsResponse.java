package com.biharibazaar.api.settings.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "StoreSettings")
public record StoreSettingsResponse(
        @Schema(description = "False while the server's default settings apply") boolean saved,
        MoneyResponse minOrderValue,
        @Schema(description = "Null when shipping is never free") MoneyResponse freeShippingThreshold,
        int reservationTtlMinutes,
        String supportEmail,
        String supportWhatsapp,
        Instant updatedAt
) {
}
