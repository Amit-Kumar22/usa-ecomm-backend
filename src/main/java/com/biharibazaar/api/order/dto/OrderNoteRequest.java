package com.biharibazaar.api.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(name = "OrderNoteRequest")
public record OrderNoteRequest(
        @Schema(example = "Customer asked for delivery after 5 pm") @NotBlank @Size(max = 2000) String note
) {
}
