package com.biharibazaar.api.media.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

@Schema(name = "PresignedUploadRequest")
public record PresignedUploadRequest(
        @Schema(example = "image/webp") @NotBlank
        @Pattern(regexp = "^image/(jpeg|png|webp)$", message = "must be image/jpeg, image/png or image/webp")
        String contentType,
        @Schema(description = "Exact file size in bytes", example = "184320") @Positive long sizeBytes,
        @Schema(example = "thekua-500g.webp") @Size(max = 255) String filename
) {
}
