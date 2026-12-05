package com.biharibazaar.api.report.dto;

import com.biharibazaar.api.report.domain.ColumnType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Schema(name = "Report", description = "Rows are objects keyed by column key. MONEY values are decimals in major units, "
        + "with the currency in the column label; DATETIME values are UTC.")
public record ReportTable(
        @Schema(example = "sales") String report,
        String title,
        @Schema(description = "Null for reports that ignore the period") LocalDate from,
        LocalDate to,
        @Schema(example = "America/New_York") String timeZone,
        Instant generatedAt,
        List<Column> columns,
        List<Map<String, Object>> rows,
        @Schema(description = "Sums of the numeric columns that add up; null when there are none") Map<String, Object> totals,
        List<String> notes
) {

    public record Column(String key, String label, ColumnType type) {
    }
}
