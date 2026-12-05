package com.biharibazaar.api.stockalert.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.security.CurrentUser;
import com.biharibazaar.api.stockalert.dto.StockAlertRequest;
import com.biharibazaar.api.stockalert.dto.StockAlertResponse;
import com.biharibazaar.api.stockalert.service.StockAlertService;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping(ApiPaths.V1 + "/me/stock-alerts")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@Tag(name = "Customer: back-in-stock alerts", description = "Ask to be told when an out-of-stock item can be bought again. "
        + "We send one email, push notification and in-app message, then the alert is NOTIFIED.")
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not signed in")
})
public class StockAlertController {

    private final StockAlertService service;

    @Operation(summary = "Notify me when back in stock", description = "Only for variants that are OUT_OF_STOCK. "
            + "Asking again for the same variant returns the existing alert.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Subscribed"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "404", description = "Variant not found or not sold"),
            @ApiResponse(responseCode = "409", description = "VARIANT_IN_STOCK: add it to the cart instead"),
            @ApiResponse(responseCode = "422", description = "STOCK_ALERT_LIMIT_REACHED: at most 50 active alerts")
    })
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public StockAlertResponse subscribe(@Valid @RequestBody StockAlertRequest request) {
        return service.subscribe(CurrentUser.publicId(), request);
    }

    @Operation(summary = "List my alerts", description = "ACTIVE and NOTIFIED alerts, newest first")
    @ApiResponse(responseCode = "200", description = "Alerts with current availability")
    @GetMapping
    public PageResponse<StockAlertResponse> list(@RequestParam(defaultValue = "0") @Min(0) int page,
                                                 @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.list(CurrentUser.publicId(), page, size);
    }

    @Operation(summary = "Remove an alert")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Removed"),
            @ApiResponse(responseCode = "404", description = "Not your alert")
    })
    @DeleteMapping("/{alertId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@PathVariable String alertId) {
        service.cancel(CurrentUser.publicId(), alertId);
    }
}
