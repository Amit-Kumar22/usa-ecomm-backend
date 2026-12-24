package com.biharibazaar.api.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "ZipLookup", description = "City and state for a ZIP code, from USPS")
public record ZipLookupResponse(
        @Schema(example = "10001") String zip,
        @Schema(description = "False when unknown, or when the lookup is off or unavailable") boolean found,
        @Schema(example = "NEW YORK") String city,
        @Schema(example = "NY") String state,
        @Schema(description = "We deliver to this state") boolean shippable
) {
}
