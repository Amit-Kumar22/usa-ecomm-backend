package com.biharibazaar.api.issue.dto;

import com.biharibazaar.api.issue.domain.IssueType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Set;

@Schema(name = "CreateIssueRequest")
public record CreateIssueRequest(
        @NotNull IssueType type,
        @Schema(example = "One pack arrived open") @NotBlank @Size(max = 2000) String description,
        @NotEmpty @Size(max = 50) List<@NotNull @Valid Item> items,
        @Schema(description = "photoId of uploaded photos. Required for DAMAGED and WRONG_ITEM")
        @Size(max = 10) Set<@NotBlank @Size(max = 36) String> photoIds
) {

    @Schema(name = "IssueItemRequest")
    public record Item(
            @Schema(description = "variantId from the order") @NotBlank @Size(max = 36) String variantId,
            @Schema(description = "Units affected", example = "1") @NotNull @Min(1) @Max(1000) Integer quantity,
            @Schema(description = "SIZE_EXCHANGE only, and required there: variantId of the size wanted instead. It must be "
                    + "another live size of the same clothing product, costing no more than was paid")
            @Size(max = 36) String exchangeVariantId
    ) {
    }
}
