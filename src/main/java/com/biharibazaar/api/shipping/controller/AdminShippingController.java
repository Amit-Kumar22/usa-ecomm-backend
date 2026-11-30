package com.biharibazaar.api.shipping.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.shipping.domain.ServiceLevel;
import com.biharibazaar.api.shipping.dto.ShippingSlabsRequest;
import com.biharibazaar.api.shipping.dto.ShippingZoneRequest;
import com.biharibazaar.api.shipping.dto.ShippingZoneResponse;
import com.biharibazaar.api.shipping.service.AdminShippingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

@Tag(name = "Admin: shipping rates", description = "US zones and weight slabs. Roles: ADMIN, SUPER_ADMIN")
@RestController
@RequestMapping(ApiPaths.ADMIN + "/shipping/zones")
@PreAuthorize(Role.HAS_ADMIN)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "403", description = "Requires ADMIN or SUPER_ADMIN")
})
public class AdminShippingController {

    private final AdminShippingService service;

    @Operation(summary = "List shipping zones with their rates")
    @ApiResponse(responseCode = "200", description = "Zones")
    @GetMapping
    public List<ShippingZoneResponse> list() {
        return service.list();
    }

    @Operation(summary = "Get a shipping zone")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Zone"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    @GetMapping("/{zoneId}")
    public ShippingZoneResponse get(@PathVariable String zoneId) {
        return service.get(zoneId);
    }

    @Operation(summary = "Create a shipping zone", description = "Then set its rates for each service level.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Created"),
            @ApiResponse(responseCode = "400", description = "Unknown or unshippable state"),
            @ApiResponse(responseCode = "409", description = "SHIPPING_ZONE_CONFLICT: code in use, or a state is in another zone")
    })
    @PostMapping
    public ResponseEntity<ShippingZoneResponse> create(@Valid @RequestBody ShippingZoneRequest request) {
        ShippingZoneResponse created = service.create(request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.publicId()).toUri()).body(created);
    }

    @Operation(summary = "Update a shipping zone", description = "Replaces its name, states and active flag.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Updated"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "404", description = "Not found"),
            @ApiResponse(responseCode = "409", description = "SHIPPING_ZONE_CONFLICT")
    })
    @PutMapping("/{zoneId}")
    public ShippingZoneResponse update(@PathVariable String zoneId, @Valid @RequestBody ShippingZoneRequest request) {
        return service.update(zoneId, request);
    }

    @Operation(summary = "Replace the weight slabs of a service level", description = "Each slab covers weights up to and "
            + "including upToWeightG. The smallest slab that fits is used; heavier orders cannot use this service level.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Replaced"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    @PutMapping("/{zoneId}/rates/{serviceLevel}")
    public ShippingZoneResponse replaceSlabs(@PathVariable String zoneId, @PathVariable ServiceLevel serviceLevel,
                                             @Valid @RequestBody ShippingSlabsRequest request) {
        return service.replaceSlabs(zoneId, serviceLevel, request);
    }

    @Operation(summary = "Delete a shipping zone", description = "Only when it has no rates. Past orders are not affected.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Deleted"),
            @ApiResponse(responseCode = "404", description = "Not found"),
            @ApiResponse(responseCode = "409", description = "SHIPPING_ZONE_CONFLICT: it still has rates")
    })
    @DeleteMapping("/{zoneId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String zoneId) {
        service.delete(zoneId);
    }
}
