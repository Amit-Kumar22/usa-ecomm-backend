package com.biharibazaar.api.user.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.user.dto.UsStateResponse;
import com.biharibazaar.api.user.mapper.AddressMapper;
import com.biharibazaar.api.user.service.UsStateDirectory;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.List;

@Tag(name = "Reference data", description = "Public lookup data for forms")
@RestController
@RequestMapping(ApiPaths.PUBLIC)
@RequiredArgsConstructor
@SecurityRequirements
public class PublicReferenceController {

    private final UsStateDirectory usStateDirectory;
    private final AddressMapper addressMapper;

    @Operation(summary = "US states and territories",
            description = "USPS codes for address forms. Only entries with shippable=true are accepted for delivery.")
    @ApiResponse(responseCode = "200", description = "States sorted by name")
    @GetMapping("/us-states")
    public ResponseEntity<List<UsStateResponse>> usStates() {
        List<UsStateResponse> states = usStateDirectory.all().stream().map(addressMapper::toResponse).toList();
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePublic()).body(states);
    }
}
