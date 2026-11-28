package com.biharibazaar.api.catalog.controller;

import com.biharibazaar.api.catalog.csv.ProductCsvService;
import com.biharibazaar.api.catalog.dto.CsvImportReport;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;

@Tag(name = "Admin: catalog CSV", description = "Bulk import/export of products and variants")
@RestController
@RequestMapping(ApiPaths.ADMIN + "/catalog/products")
@PreAuthorize(Role.HAS_ADMIN)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "403", description = "Requires ADMIN or SUPER_ADMIN")
})
public class AdminCatalogCsvController {

    private static final long MAX_CSV_BYTES = 5L * 1024 * 1024;

    private final ProductCsvService csvService;
    private final Clock clock;

    @Operation(summary = "Export products and variants as CSV", description = "One row per variant, UTF-8 with BOM (opens cleanly in Excel)")
    @ApiResponse(responseCode = "200", description = "CSV file")
    @GetMapping(value = "/export", produces = "text/csv")
    public void export(HttpServletResponse response) throws IOException {
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                .filename("products-" + LocalDate.now(clock.withZone(ZoneOffset.UTC)) + ".csv").build().toString());
        Writer writer = new OutputStreamWriter(response.getOutputStream(), StandardCharsets.UTF_8);
        writer.write('﻿');
        csvService.exportProducts(writer);
        writer.flush();
    }

    @Operation(summary = "Import products and variants from CSV",
            description = "All-or-nothing: changes are saved only if every row is valid. Use dryRun=true to validate only. "
                    + "Products are matched by product_slug, variants by sku.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Report; check 'applied' and 'errors'"),
            @ApiResponse(responseCode = "400", description = "Not a CSV, bad header, or too many rows")
    })
    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public CsvImportReport importCsv(@RequestPart("file") MultipartFile file,
                                     @Parameter(description = "Validate without saving") @RequestParam(defaultValue = "false")
                                     boolean dryRun) throws IOException {
        if (file.isEmpty()) {
            throw ValidationException.ofField("file", "must not be empty", "NotEmpty");
        }
        if (file.getSize() > MAX_CSV_BYTES) {
            throw ValidationException.ofField("file", "must be at most 5 MB", "Size");
        }
        try (InputStream in = file.getInputStream()) {
            return csvService.importProducts(in, dryRun);
        }
    }
}
