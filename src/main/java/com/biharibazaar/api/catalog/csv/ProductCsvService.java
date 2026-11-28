package com.biharibazaar.api.catalog.csv;

import com.biharibazaar.api.catalog.dto.CsvImportReport;

import java.io.InputStream;
import java.io.Writer;

/**
 * Bulk product and variant exchange in CSV (see {@link ProductCsvColumns} for the layout).
 *
 * <p>Import is all-or-nothing: every row is validated with the same rules as the admin API, and the
 * changes are saved only when no row has an error and {@code dryRun} is false. Products are matched
 * by slug and variants by SKU, so re-importing an export updates in place. Images are not part of the CSV.
 */
public interface ProductCsvService {

    int MAX_ROWS = 5000;

    void exportProducts(Writer writer);

    CsvImportReport importProducts(InputStream csv, boolean dryRun);
}
