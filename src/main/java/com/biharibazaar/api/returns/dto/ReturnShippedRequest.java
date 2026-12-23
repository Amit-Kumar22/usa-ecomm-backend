package com.biharibazaar.api.returns.dto;

import jakarta.validation.constraints.Size;

public record ReturnShippedRequest(@Size(max = 60) String carrier, @Size(max = 80) String trackingNumber) {
}
