package com.biharibazaar.api.report.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.report.dto.ExchangeRateRequest;
import com.biharibazaar.api.report.dto.ExchangeRateResponse;
import com.biharibazaar.api.report.service.ExchangeRateService;
import com.biharibazaar.api.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Admin: exchange rates", description = "USD/INR rates by date, used only for internal margin and cost "
        + "reports. Roles: ADMIN, SUPER_ADMIN")
@RestController
@Validated
@RequestMapping(ApiPaths.ADMIN + "/exchange-rates")
@PreAuthorize(Role.HAS_ADMIN)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "403", description = "Requires ADMIN or SUPER_ADMIN")
})
public class AdminExchangeRateController {

    private final ExchangeRateService service;

    @Operation(summary = "List rates", description = "Newest effective date first")
    @ApiResponse(responseCode = "200", description = "A page of rates")
    @GetMapping
    public PageResponse<ExchangeRateResponse> list(@RequestParam(defaultValue = "0") @Min(0) int page,
                                                   @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.list(page, size);
    }

    @Operation(summary = "Add a rate", description = "Used from effectiveDate until the next rate")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Added"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "409", description = "A rate from that date already exists")
    })
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ExchangeRateResponse create(@Valid @RequestBody ExchangeRateRequest request) {
        return service.create(request);
    }

    @Operation(summary = "Change a rate", description = "Reports made later use the new value")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Changed"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "404", description = "Not found"),
            @ApiResponse(responseCode = "409", description = "A rate from that date already exists")
    })
    @PutMapping("/{rateId}")
    public ExchangeRateResponse update(@PathVariable String rateId, @Valid @RequestBody ExchangeRateRequest request) {
        return service.update(rateId, request);
    }

    @Operation(summary = "Delete a rate")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Deleted"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    @DeleteMapping("/{rateId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String rateId) {
        service.delete(rateId);
    }
}
