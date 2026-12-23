package com.biharibazaar.api.sale.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.sale.dto.SaleResponse;
import com.biharibazaar.api.sale.service.SaleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Sales", description = "Running sales and those starting within 7 days, for banners and countdowns. "
        + "Sale prices are already in the products' price and compareAtPrice.")
@RestController
@RequestMapping(ApiPaths.PUBLIC + "/sales")
@RequiredArgsConstructor
public class PublicSaleController {

    private final SaleService service;

    @Operation(summary = "Current and upcoming sales", description = "status RUNNING: count down to endsAt. "
            + "status SCHEDULED: count down to startsAt")
    @ApiResponse(responseCode = "200", description = "Sales, soonest start first")
    @GetMapping
    public List<SaleResponse> list() {
        return service.storefront();
    }

    @Operation(summary = "A current or upcoming sale", description = "For a sale landing page")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The sale"),
            @ApiResponse(responseCode = "404", description = "No such current or upcoming sale")
    })
    @GetMapping("/{slug}")
    public SaleResponse get(@PathVariable String slug) {
        return service.storefront(slug);
    }
}
