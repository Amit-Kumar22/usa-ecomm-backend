package com.biharibazaar.api.sale.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.sale.domain.SaleStatus;
import com.biharibazaar.api.sale.dto.SaleRequest;
import com.biharibazaar.api.sale.dto.SaleResponse;
import com.biharibazaar.api.sale.service.SaleService;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Admin: sales", description = "Scheduled and flash sales. At startsAt the products' prices drop by "
        + "percentOff (the old price shows struck through); at endsAt they go back. Checked every minute. ADMIN and "
        + "SUPER_ADMIN.")
@RestController
@Validated
@RequestMapping(ApiPaths.ADMIN + "/sales")
@PreAuthorize(Role.HAS_ADMIN)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not signed in"),
        @ApiResponse(responseCode = "403", description = "Wrong role")
})
public class AdminSaleController {

    private final SaleService service;

    @Operation(summary = "List sales", description = "Newest start first")
    @ApiResponse(responseCode = "200", description = "A page of sales")
    @GetMapping
    public PageResponse<SaleResponse> list(@RequestParam(required = false) SaleStatus status,
                                           @RequestParam(defaultValue = "0") @Min(0) int page,
                                           @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.list(status, page, size);
    }

    @Operation(summary = "Get a sale")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The sale"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    @GetMapping("/{saleId}")
    public SaleResponse get(@PathVariable String saleId) {
        return service.get(saleId);
    }

    @Operation(summary = "Schedule a sale", description = "A product already in a running sale keeps that sale's price")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Scheduled"),
            @ApiResponse(responseCode = "400", description = "Bad dates, products or categories"),
            @ApiResponse(responseCode = "409", description = "Slug taken")
    })
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SaleResponse create(@Valid @RequestBody SaleRequest request) {
        return service.create(request);
    }

    @Operation(summary = "Change a scheduled sale", description = "Not possible once it started")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Changed"),
            @ApiResponse(responseCode = "400", description = "Bad dates, products or categories"),
            @ApiResponse(responseCode = "404", description = "Not found"),
            @ApiResponse(responseCode = "409", description = "Already started or finished")
    })
    @PutMapping("/{saleId}")
    public SaleResponse update(@PathVariable String saleId, @Valid @RequestBody SaleRequest request) {
        return service.update(saleId, request);
    }

    @Operation(summary = "Stop a sale", description = "Cancels a scheduled sale, or ends a running one now and puts "
            + "the prices back (except prices staff changed during the sale)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Stopped"),
            @ApiResponse(responseCode = "404", description = "Not found"),
            @ApiResponse(responseCode = "409", description = "Already finished")
    })
    @PostMapping("/{saleId}/stop")
    public SaleResponse stop(@PathVariable String saleId) {
        return service.stop(saleId);
    }
}
