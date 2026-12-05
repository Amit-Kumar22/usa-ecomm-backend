package com.biharibazaar.api.report.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "ReportInfo")
public record ReportInfoResponse(
        @Schema(example = "sales") String report,
        String title,
        String description,
        @Schema(description = "False when the report shows the current state and ignores the range") boolean usesPeriod
) {
}
