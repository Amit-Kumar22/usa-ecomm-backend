package com.biharibazaar.api.pricealert.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.pricealert.dto.PriceAlertRequest;
import com.biharibazaar.api.pricealert.dto.PriceAlertResponse;
import com.biharibazaar.api.pricealert.service.PriceAlertService;
import com.biharibazaar.api.security.CurrentUser;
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

@Tag(name = "Price-drop alerts", description = "Tell me when the price drops. Checked every 15 minutes; each alert "
        + "fires once (email, push and inbox), then shows NOTIFIED. Setting it again restarts it from today's price.")
@RestController
@Validated
@RequestMapping(ApiPaths.V1 + "/me/price-alerts")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not signed in")
})
public class PriceAlertController {

    private final PriceAlertService service;

    @Operation(summary = "Watch a price", description = "Any drop, or down to targetPrice. Repeating it is harmless")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Watching"),
            @ApiResponse(responseCode = "400", description = "Target not below the current price"),
            @ApiResponse(responseCode = "404", description = "No such variant on sale"),
            @ApiResponse(responseCode = "422", description = "50 active alerts already")
    })
    @PostMapping
    public PriceAlertResponse watch(@Valid @RequestBody PriceAlertRequest request) {
        return service.watch(CurrentUser.publicId(), request);
    }

    @Operation(summary = "My price alerts", description = "ACTIVE and NOTIFIED, newest first")
    @ApiResponse(responseCode = "200", description = "A page of alerts")
    @GetMapping
    public PageResponse<PriceAlertResponse> list(@RequestParam(defaultValue = "0") @Min(0) int page,
                                                 @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.list(CurrentUser.publicId(), page, size);
    }

    @Operation(summary = "Stop watching")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Stopped"),
            @ApiResponse(responseCode = "404", description = "Not your alert")
    })
    @DeleteMapping("/{alertId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@PathVariable String alertId) {
        service.cancel(CurrentUser.publicId(), alertId);
    }
}
