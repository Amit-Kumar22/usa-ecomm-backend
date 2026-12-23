package com.biharibazaar.api.returns.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

public record ReturnDecisionRequest(@Schema(description = "Shown to the customer") @Size(max = 1000) String note) {
}
