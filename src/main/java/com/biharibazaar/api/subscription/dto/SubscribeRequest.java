package com.biharibazaar.api.subscription.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

@Schema(name = "SubscribeRequest")
public record SubscribeRequest(@NotBlank @Size(max = 36) String planId,
                               @Schema(description = "First box date; empty = today") @FutureOrPresent LocalDate firstBoxOn) {
}
