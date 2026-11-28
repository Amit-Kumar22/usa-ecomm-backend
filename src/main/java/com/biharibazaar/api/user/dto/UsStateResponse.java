package com.biharibazaar.api.user.dto;

import com.biharibazaar.api.user.domain.UsState;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "UsState")
public record UsStateResponse(
        @Schema(example = "CA") String code,
        @Schema(example = "California") String name,
        @Schema(example = "STATE") UsState.Category category,
        @Schema(description = "Whether we currently deliver to this state", example = "true") boolean shippable
) {
}
