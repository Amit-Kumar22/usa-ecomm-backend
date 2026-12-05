package com.biharibazaar.api.report.service;

import com.biharibazaar.api.report.domain.RangePreset;
import com.biharibazaar.api.report.domain.ReportType;
import com.biharibazaar.api.report.dto.ReportInfoResponse;
import com.biharibazaar.api.report.dto.ReportTable;
import com.biharibazaar.api.report.export.ReportFormat;

import java.time.LocalDate;
import java.util.List;

public interface ReportService {

    List<ReportInfoResponse> list();

    ReportTable generate(ReportType type, RangePreset range, LocalDate from, LocalDate to);

    ExportedReport export(ReportType type, RangePreset range, LocalDate from, LocalDate to, ReportFormat format);

    record ExportedReport(String fileName, ReportFormat format, byte[] content) {
    }
}
