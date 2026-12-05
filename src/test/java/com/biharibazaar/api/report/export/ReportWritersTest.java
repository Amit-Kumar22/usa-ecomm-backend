package com.biharibazaar.api.report.export;

import com.biharibazaar.api.report.domain.ColumnType;
import com.biharibazaar.api.report.dto.ReportTable;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ReportWritersTest {

    private static final Instant PAID = Instant.parse("2026-02-03T15:30:00Z");

    private final ReportTable table = new ReportTable("sales", "Sales", LocalDate.parse("2026-02-01"),
            LocalDate.parse("2026-02-28"), "America/New_York", Instant.parse("2026-03-01T12:00:00Z"),
            List.of(new ReportTable.Column("name", "Name", ColumnType.TEXT),
                    new ReportTable.Column("paidAt", "Paid at", ColumnType.DATETIME),
                    new ReportTable.Column("units", "Units", ColumnType.INTEGER),
                    new ReportTable.Column("amount", "Amount (USD)", ColumnType.MONEY),
                    new ReportTable.Column("share", "Share", ColumnType.PERCENT)),
            List.of(row("Thekua, \"large\"", PAID, 2L, new BigDecimal("25.98"), new BigDecimal("50.00")),
                    row("=HYPERLINK(\"x\")", null, 1L, new BigDecimal("1.00"), null)),
            Map.of("units", 3L, "amount", new BigDecimal("26.98")), List.of("A note"));

    @Test
    void csvQuotesFieldsBlocksFormulasAndUsesTheReportTimeZone() {
        String csv = new String(new CsvReportWriter().write(table), StandardCharsets.UTF_8);
        assertThat(csv).startsWith("﻿Name,Paid at,Units,Amount (USD),Share\r\n");
        assertThat(csv).contains("\"Thekua, \"\"large\"\"\",2026-02-03 10:30,2,25.98,50.00\r\n");
        assertThat(csv).contains("\"'=HYPERLINK(\"\"x\"\")\",,1,1.00,\r\n");
        assertThat(csv).endsWith("Total,,3,26.98,\r\n");
    }

    @Test
    void xlsxHasTitleHeaderRowsTotalsAndNumbers() throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(new XlsxReportWriter().write(table)))) {
            Sheet sheet = workbook.getSheet("Sales");
            assertThat(sheet.getRow(0).getCell(0).getStringCellValue()).isEqualTo("Sales");
            assertThat(sheet.getRow(1).getCell(0).getStringCellValue()).startsWith("2026-02-01 to 2026-02-28");
            assertThat(sheet.getRow(3).getCell(3).getStringCellValue()).isEqualTo("Amount (USD)");
            assertThat(sheet.getRow(4).getCell(0).getStringCellValue()).isEqualTo("Thekua, \"large\"");
            assertThat(sheet.getRow(4).getCell(3).getNumericCellValue()).isEqualTo(25.98);
            assertThat(sheet.getRow(4).getCell(4).getNumericCellValue()).isEqualTo(0.5);
            assertThat(sheet.getRow(4).getCell(1).getLocalDateTimeCellValue()).hasToString("2026-02-03T10:30");
            assertThat(sheet.getRow(5).getCell(0).getStringCellValue()).isEqualTo("=HYPERLINK(\"x\")");
            assertThat(sheet.getRow(6).getCell(0).getStringCellValue()).isEqualTo("Total");
            assertThat(sheet.getRow(6).getCell(2).getNumericCellValue()).isEqualTo(3);
            assertThat(sheet.getRow(8).getCell(0).getStringCellValue()).isEqualTo("A note");
        }
    }

    private static Map<String, Object> row(String name, Instant paidAt, long units, BigDecimal amount, BigDecimal share) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("name", name);
        row.put("paidAt", paidAt);
        row.put("units", units);
        row.put("amount", amount);
        row.put("share", share);
        return row;
    }
}
