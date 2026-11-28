package com.biharibazaar.api.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

@Schema(name = "CollectionProductsRequest", description = "Product publicIds in display order; replaces the current list")
public record CollectionProductsRequest(@NotNull @Size(max = 200) List<@NotBlank String> productIds) {
}
