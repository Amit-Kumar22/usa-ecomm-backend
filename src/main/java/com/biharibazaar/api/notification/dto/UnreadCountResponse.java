package com.biharibazaar.api.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "UnreadCount")
public record UnreadCountResponse(@Schema(example = "3") long unread) {
}
