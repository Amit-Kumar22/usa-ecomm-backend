package com.biharibazaar.api.report.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.report.domain.RangePreset;
import com.biharibazaar.api.report.dto.DashboardResponse;
import com.biharibazaar.api.report.service.DashboardService;
import com.biharibazaar.api.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@Tag(name = "Admin: dashboard", description = "Sales, customers, conversion, best sellers, stock warnings and open "
        + "issues. Roles: ADMIN, SUPER_ADMIN")
@RestController
@RequestMapping(ApiPaths.ADMIN + "/dashboard")
@PreAuthorize(Role.HAS_ADMIN)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "403", description = "Requires ADMIN or SUPER_ADMIN")
})
public class AdminDashboardController {

    private final DashboardService service;

    @Operation(summary = "Dashboard figures", description = "Amounts in USD. Days are in the report time zone. The "
            + "answer is reused for 60 seconds.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The figures"),
            @ApiResponse(responseCode = "400", description = "Bad custom range")
    })
    @GetMapping
    public DashboardResponse dashboard(
            @Parameter(description = "TODAY, LAST_7_DAYS, LAST_30_DAYS, THIS_MONTH, LAST_MONTH or CUSTOM")
            @RequestParam(defaultValue = "TODAY") RangePreset range,
            @Parameter(description = "First day, with range=CUSTOM") @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Last day (included), with range=CUSTOM") @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.dashboard(range, from, to);
    }
}
