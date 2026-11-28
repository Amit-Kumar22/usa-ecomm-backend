package com.biharibazaar.api.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(name = "CsvImportReport", description = "Nothing is saved unless applied=true (no errors and not a dry run)")
public record CsvImportReport(
        boolean dryRun,
        boolean applied,
        int totalRows,
        int productsCreated,
        int productsUpdated,
        int variantsCreated,
        int variantsUpdated,
        int rowsWithErrors,
        List<RowError> errors
) {

    @Schema(name = "CsvRowError", description = "Row numbers are 1-based and count the header as row 1")
    public record RowError(int row, String productSlug, String sku, List<String> messages) {
    }
}
