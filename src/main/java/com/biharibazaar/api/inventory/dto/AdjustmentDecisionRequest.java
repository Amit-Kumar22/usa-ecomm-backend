package com.biharibazaar.api.inventory.dto;

import jakarta.validation.constraints.Size;

public record AdjustmentDecisionRequest(@Size(max = 500) String note) {
}
