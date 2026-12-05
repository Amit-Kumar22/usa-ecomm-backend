package com.biharibazaar.api.report.controller;

import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.report.domain.RangePreset;
import com.biharibazaar.api.report.domain.ReportType;
import com.biharibazaar.api.report.dto.ReportInfoResponse;
import com.biharibazaar.api.report.dto.ReportTable;
import com.biharibazaar.api.report.export.ReportFormat;
import com.biharibazaar.api.report.service.ReportService;
import com.biharibazaar.api.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@Tag(name = "Admin: reports", description = "Sales, product sales, inventory valuation, gross margin, coupons, shipping "
        + "cost, refunds and the GST export register, as JSON or CSV/XLSX. Roles: ADMIN, SUPER_ADMIN")
@RestController
@RequestMapping(ApiPaths.ADMIN + "/reports")
@PreAuthorize(Role.HAS_ADMIN)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "403", description = "Requires ADMIN or SUPER_ADMIN")
})
public class AdminReportController {

    private static final String REPORT_NAMES = "sales, product-sales, inventory-valuation, gross-margin, coupon-usage, "
            + "shipping-cost, refunds or gst-export";

    private final ReportService service;

    @Operation(summary = "List the reports")
    @ApiResponse(responseCode = "200", description = "The reports")
    @GetMapping
    public List<ReportInfoResponse> list() {
        return service.list();
    }

    @Operation(summary = "Run a report", description = "Days are in the report time zone (America/New_York unless "
            + "changed). range=CUSTOM needs from and to.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The report"),
            @ApiResponse(responseCode = "400", description = "Bad range, or more rows than allowed (INVALID_REPORT_RANGE)"),
            @ApiResponse(responseCode = "404", description = "Unknown report"),
            @ApiResponse(responseCode = "422", description = "EXCHANGE_RATE_MISSING: add a USD/INR rate first")
    })
    @GetMapping("/{report}")
    public ReportTable generate(
            @Parameter(description = REPORT_NAMES) @PathVariable String report,
            @RequestParam(defaultValue = "LAST_30_DAYS") RangePreset range,
            @Parameter(description = "First day, with range=CUSTOM") @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Last day (included), with range=CUSTOM") @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.generate(type(report), range, from, to);
    }

    @Operation(summary = "Download a report", description = "CSV (UTF-8, opens in Excel) or XLSX, with a totals row")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The file", content = {
                    @Content(mediaType = "text/csv", schema = @Schema(type = "string", format = "binary")),
                    @Content(mediaType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                            schema = @Schema(type = "string", format = "binary"))}),
            @ApiResponse(responseCode = "400", description = "Bad range, or more rows than allowed"),
            @ApiResponse(responseCode = "404", description = "Unknown report"),
            @ApiResponse(responseCode = "422", description = "EXCHANGE_RATE_MISSING")
    })
    @GetMapping(value = "/{report}/export", produces = {"text/csv", "application/vnd.openxmlformats-officedocument"
            + ".spreadsheetml.sheet", MediaType.APPLICATION_PROBLEM_JSON_VALUE})
    public ResponseEntity<byte[]> export(
            @Parameter(description = REPORT_NAMES) @PathVariable String report,
            @RequestParam(defaultValue = "XLSX") ReportFormat format,
            @RequestParam(defaultValue = "LAST_30_DAYS") RangePreset range,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        ReportService.ExportedReport file = service.export(type(report), range, from, to, format);
        return ResponseEntity.ok()
                .contentType(file.format().mediaType())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(file.fileName())
                        .build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(file.content());
    }

    private static ReportType type(String report) {
        return ReportType.fromSlug(report).orElseThrow(() -> NotFoundException.of("Report", report));
    }
}
