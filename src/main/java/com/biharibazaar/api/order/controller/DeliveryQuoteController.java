package com.biharibazaar.api.order.controller;

import com.biharibazaar.api.common.validation.ValidationPatterns;
import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.order.dto.DeliveryQuoteResponse;
import com.biharibazaar.api.order.service.DeliveryQuoteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Delivery estimate", description = "Shipping fee and arrival dates on the product page, before checkout")
@RestController
@Validated
@RequiredArgsConstructor
public class DeliveryQuoteController {

    private final DeliveryQuoteService service;

    @Operation(summary = "Delivery fee and dates for a product", description = "Public. Ask the shopper for their state "
            + "(or prefill it from the default address). Dates count business days from today, US Eastern")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Options, cheapest first; empty when the state is not served"),
            @ApiResponse(responseCode = "400", description = "Bad state, ZIP or quantity"),
            @ApiResponse(responseCode = "404", description = "No such variant on sale")
    })
    @GetMapping(ApiPaths.PUBLIC + "/delivery-quote")
    public DeliveryQuoteResponse quote(
            @Parameter(description = "Variant public id") @RequestParam String variantId,
            @RequestParam(defaultValue = "1") @Min(1) @Max(50) int quantity,
            @Parameter(description = "Two-letter US state code", example = "NJ")
            @RequestParam @Pattern(regexp = "^[A-Za-z]{2}$") String state,
            @Parameter(description = "Optional ZIP", example = "08817")
            @RequestParam(required = false) @Pattern(regexp = ValidationPatterns.US_ZIP) String zip) {
        return service.quote(variantId, quantity, state, zip);
    }
}
