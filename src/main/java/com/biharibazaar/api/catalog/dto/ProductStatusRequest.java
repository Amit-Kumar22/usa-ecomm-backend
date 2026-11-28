package com.biharibazaar.api.catalog.dto;

import com.biharibazaar.api.catalog.domain.ProductStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(name = "ProductStatusRequest", description = "ACTIVE requires the product to pass the publish checks")
public record ProductStatusRequest(@Schema(example = "ACTIVE") @NotNull ProductStatus status) {
}
