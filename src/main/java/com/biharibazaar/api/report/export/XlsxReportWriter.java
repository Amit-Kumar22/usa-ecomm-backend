package com.biharibazaar.api.report.export;

import com.biharibazaar.api.report.domain.ColumnType;
import com.biharibazaar.api.report.dto.ReportTable;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CreationHelper;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.WorkbookUtil;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * One sheet: title, period, header, rows, totals and notes. Streams rows so large reports stay small in memory.
 */
@Component
public class XlsxReportWriter {

    private static final int ROWS_IN_MEMORY = 200;
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    public byte[] write(ReportTable table) {
        ZoneId zone = ZoneId.of(table.timeZone());
        try (SXSSFWorkbook workbook = new SXSSFWorkbook(ROWS_IN_MEMORY);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Styles styles = new Styles(workbook);
            Sheet sheet = workbook.createSheet(WorkbookUtil.createSafeSheetName(table.title()));
            List<ReportTable.Column> columns = table.columns();
            int r = 0;
            text(sheet.createRow(r++), 0, table.title(), styles.bold);
            text(sheet.createRow(r++), 0, subtitle(table, zone), null);
            r++;
            Row header = sheet.createRow(r++);
            for (int c = 0; c < columns.size(); c++) {
                text(header, c, columns.get(c).label(), styles.bold);
                sheet.setColumnWidth(c, width(columns.get(c)));
            }
            sheet.createFreezePane(0, r);
            for (Map<String, Object> values : table.rows()) {
                Row row = sheet.createRow(r++);
                for (int c = 0; c < columns.size(); c++) {
                    value(row, c, values.get(columns.get(c).key()), columns.get(c).type(), zone, styles, false);
                }
            }
            if (table.totals() != null) {
                Row row = sheet.createRow(r++);
                text(row, 0, "Total", styles.bold);
                for (int c = 1; c < columns.size(); c++) {
                    value(row, c, table.totals().get(columns.get(c).key()), columns.get(c).type(), zone, styles, true);
                }
            }
            r++;
            for (String note : table.notes()) {
                text(sheet.createRow(r++), 0, note, null);
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("The spreadsheet could not be written", e);
        }
    }

    private static String subtitle(ReportTable table, ZoneId zone) {
        String period = table.from() == null ? "As of " + STAMP.format(table.generatedAt().atZone(zone))
                : table.from() + " to " + table.to();
        return period + " (" + table.timeZone() + "). Generated " + STAMP.format(table.generatedAt().atZone(zone)) + ".";
    }

    private static void value(Row row, int c, Object value, ColumnType type, ZoneId zone, Styles styles, boolean total) {
        if (value == null) {
            return;
        }
        Cell cell = row.createCell(c);
        switch (value) {
            case BigDecimal decimal when type == ColumnType.PERCENT -> {
                cell.setCellValue(decimal.movePointLeft(2).doubleValue());
                cell.setCellStyle(styles.of(type, total));
            }
            case Number number -> {
                cell.setCellValue(number.doubleValue());
                cell.setCellStyle(styles.of(type, total));
            }
            case LocalDate date -> {
                cell.setCellValue(date);
                cell.setCellStyle(styles.of(ColumnType.DATE, total));
            }
            case Instant instant -> {
                cell.setCellValue(instant.atZone(zone).toLocalDateTime());
                cell.setCellStyle(styles.of(ColumnType.DATETIME, total));
            }
            case Boolean bool -> cell.setCellValue(bool ? "Yes" : "No");
            default -> cell.setCellValue(value.toString());
        }
    }

    private static void text(Row row, int c, String value, CellStyle style) {
        Cell cell = row.createCell(c);
        cell.setCellValue(value);
        if (style != null) {
            cell.setCellStyle(style);
        }
    }

    private static int width(ReportTable.Column column) {
        int characters = switch (column.type()) {
            case TEXT -> Math.max(14, Math.min(40, column.label().length() + 2));
            case DATETIME -> 17;
            default -> Math.max(12, Math.min(24, column.label().length() + 2));
        };
        return characters * 256;
    }

    private static final class Styles {

        private final CellStyle bold;
        private final Map<ColumnType, CellStyle> plain = new EnumMap<>(ColumnType.class);
        private final Map<ColumnType, CellStyle> totals = new EnumMap<>(ColumnType.class);

        Styles(SXSSFWorkbook workbook) {
            Font boldFont = workbook.createFont();
            boldFont.setBold(true);
            bold = workbook.createCellStyle();
            bold.setFont(boldFont);
            CreationHelper helper = workbook.getCreationHelper();
            for (ColumnType type : ColumnType.values()) {
                String format = switch (type) {
                    case INTEGER -> "#,##0";
                    case DECIMAL -> "#,##0.0000";
                    case MONEY -> "#,##0.00";
                    case PERCENT -> "0.00%";
                    case DATE -> "yyyy-mm-dd";
                    case DATETIME -> "yyyy-mm-dd hh:mm";
                    case TEXT -> "@";
                };
                CellStyle style = workbook.createCellStyle();
                style.setDataFormat(helper.createDataFormat().getFormat(format));
                plain.put(type, style);
                CellStyle total = workbook.createCellStyle();
                total.cloneStyleFrom(style);
                total.setFont(boldFont);
                totals.put(type, total);
            }
        }

        CellStyle of(ColumnType type, boolean total) {
            return (total ? totals : plain).get(type);
        }
    }
}
