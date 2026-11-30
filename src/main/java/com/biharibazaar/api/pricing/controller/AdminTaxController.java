package com.biharibazaar.api.pricing.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.pricing.dto.CustomsFeeRequest;
import com.biharibazaar.api.pricing.dto.CustomsFeeResponse;
import com.biharibazaar.api.pricing.dto.DutyRateRequest;
import com.biharibazaar.api.pricing.dto.DutyRateResponse;
import com.biharibazaar.api.pricing.dto.SalesTaxRuleRequest;
import com.biharibazaar.api.pricing.dto.SalesTaxRuleResponse;
import com.biharibazaar.api.pricing.service.AdminTaxService;
import com.biharibazaar.api.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Admin: duties & sales tax", description = "Roles: ADMIN, SUPER_ADMIN")
@RestController
@RequestMapping(ApiPaths.ADMIN)
@PreAuthorize(Role.HAS_ADMIN)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "403", description = "Requires ADMIN or SUPER_ADMIN")
})
public class AdminTaxController {

    private final AdminTaxService service;

    @Operation(summary = "List import duty rates")
    @ApiResponse(responseCode = "200", description = "Rates by HS code")
    @GetMapping("/duties/rates")
    public List<DutyRateResponse> dutyRates() {
        return service.dutyRates();
    }

    @Operation(summary = "Add an import duty rate", description = "Every product on sale needs a matching rate; checkout is "
            + "blocked for products without one.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Created"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "409", description = "DUTY_RATE_ALREADY_EXISTS")
    })
    @PostMapping("/duties/rates")
    @ResponseStatus(HttpStatus.CREATED)
    public DutyRateResponse createDutyRate(@Valid @RequestBody DutyRateRequest request) {
        return service.createDutyRate(request);
    }

    @Operation(summary = "Update an import duty rate", description = "Existing orders keep their duties.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Updated"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "404", description = "Not found"),
            @ApiResponse(responseCode = "409", description = "DUTY_RATE_ALREADY_EXISTS")
    })
    @PutMapping("/duties/rates/{rateId}")
    public DutyRateResponse updateDutyRate(@PathVariable String rateId, @Valid @RequestBody DutyRateRequest request) {
        return service.updateDutyRate(rateId, request);
    }

    @Operation(summary = "Delete an import duty rate")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Deleted"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    @DeleteMapping("/duties/rates/{rateId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteDutyRate(@PathVariable String rateId) {
        service.deleteDutyRate(rateId);
    }

    @Operation(summary = "Get the customs fee")
    @ApiResponse(responseCode = "200", description = "The fee, or configured=false")
    @GetMapping("/duties/customs-fee")
    public CustomsFeeResponse customsFee() {
        return service.customsFee();
    }

    @Operation(summary = "Set the customs fee", description = "Fixed processing and brokerage fee per order. Checkout is "
            + "blocked until it is set; use 0 for no fee.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Saved"),
            @ApiResponse(responseCode = "400", description = "Validation failed")
    })
    @PutMapping("/duties/customs-fee")
    public CustomsFeeResponse setCustomsFee(@Valid @RequestBody CustomsFeeRequest request) {
        return service.setCustomsFee(request);
    }

    @Operation(summary = "List sales tax rules", description = "States without an enabled rule are not taxed.")
    @ApiResponse(responseCode = "200", description = "Rules by state")
    @GetMapping("/sales-tax/rules")
    public List<SalesTaxRuleResponse> salesTaxRules() {
        return service.salesTaxRules();
    }

    @Operation(summary = "Set a state's sales tax rule", description = "Creates or replaces it. Set enabled=false to stop "
            + "collecting tax there.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Saved"),
            @ApiResponse(responseCode = "400", description = "Validation failed or unknown state")
    })
    @PutMapping("/sales-tax/rules/{stateCode}")
    public SalesTaxRuleResponse setSalesTaxRule(@Parameter(example = "NJ") @PathVariable String stateCode,
                                                @Valid @RequestBody SalesTaxRuleRequest request) {
        return service.setSalesTaxRule(stateCode, request);
    }
}
