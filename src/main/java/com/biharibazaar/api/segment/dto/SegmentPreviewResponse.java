package com.biharibazaar.api.segment.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(name = "SegmentPreview")
public record SegmentPreviewResponse(long customerCount, @Schema(description = "Up to 20") List<SegmentCustomerResponse> sample) {
}
