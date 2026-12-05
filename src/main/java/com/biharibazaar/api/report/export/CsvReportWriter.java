package com.biharibazaar.api.report.export;

import com.biharibazaar.api.report.dto.ReportTable;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

/**
 * RFC 4180 CSV with a UTF-8 byte order mark, so Excel shows names correctly. A last row holds the totals.
 */
@Component
public class CsvReportWriter {

    private static final String BOM = "﻿";

    public byte[] write(ReportTable table) {
        ZoneId zone = ZoneId.of(table.timeZone());
        StringBuilder out = new StringBuilder(BOM);
        List<ReportTable.Column> columns = table.columns();
        line(out, columns.stream().map(column -> CellText.safe(column.label())).toList());
        for (Map<String, Object> row : table.rows()) {
            line(out, columns.stream().map(column -> CellText.of(row.get(column.key()), column.type(), zone)).toList());
        }
        if (table.totals() != null) {
            line(out, columns.stream().map(column -> columns.indexOf(column) == 0 ? "Total"
                    : CellText.of(table.totals().get(column.key()), column.type(), zone)).toList());
        }
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static void line(StringBuilder out, List<String> cells) {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                out.append(',');
            }
            out.append(quote(cells.get(i)));
        }
        out.append("\r\n");
    }

    private static String quote(String cell) {
        if (cell.indexOf(',') < 0 && cell.indexOf('"') < 0 && cell.indexOf('\n') < 0 && cell.indexOf('\r') < 0) {
            return cell;
        }
        return '"' + cell.replace("\"", "\"\"") + '"';
    }
}
