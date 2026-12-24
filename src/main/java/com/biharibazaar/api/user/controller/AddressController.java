package com.biharibazaar.api.user.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.security.CurrentUser;
import com.biharibazaar.api.user.dto.AddressRequest;
import com.biharibazaar.api.user.dto.AddressResponse;
import com.biharibazaar.api.user.service.AddressService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.biharibazaar.api.user.dto.AddressVerificationResponse;
import com.biharibazaar.api.user.dto.AddressVerifyRequest;
import com.biharibazaar.api.user.verification.AddressVerifier;

import java.util.List;

@Tag(name = "Addresses", description = "The signed-in user's US delivery addresses")
@RestController
@RequestMapping(ApiPaths.V1 + "/me/addresses")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "403", description = "ACCOUNT_BLOCKED")
})
public class AddressController {

    private final AddressService addressService;
    private final AddressVerifier addressVerifier;

    @Operation(summary = "Check an address with USPS before saving",
            description = "Returns what USPS found and its standard form, to show a \"Did you mean…?\" choice. "
                    + "Saving checks again (from a 1-hour cache). When the check is off the status is NOT_CHECKED; "
                    + "when USPS is down it is UNAVAILABLE and the address can still be saved.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The check result"),
            @ApiResponse(responseCode = "400", description = "Missing or badly formatted field"),
            @ApiResponse(responseCode = "429", description = "Too many checks; see Retry-After")
    })
    @PostMapping("/verify")
    public AddressVerificationResponse verify(@Valid @RequestBody AddressVerifyRequest request) {
        return addressVerifier.verify(request);
    }

    @Operation(summary = "List my addresses", description = "The default address comes first.")
    @ApiResponse(responseCode = "200", description = "Addresses")
    @GetMapping
    public List<AddressResponse> list() {
        return addressService.list(CurrentUser.publicId());
    }

    @Operation(summary = "Get one address")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Address"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    @GetMapping("/{addressId}")
    public AddressResponse get(@PathVariable String addressId) {
        return addressService.get(CurrentUser.publicId(), addressId);
    }

    @Operation(summary = "Add an address",
            description = "US only. PO boxes and states we do not ship to are rejected. The first address becomes the default.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Created"),
            @ApiResponse(responseCode = "400", description = "Validation failed (state, ZIP, phone, PO box)"),
            @ApiResponse(responseCode = "422", description = "ADDRESS_LIMIT_REACHED")
    })
    @PostMapping
    public ResponseEntity<AddressResponse> create(@Valid @RequestBody AddressRequest request) {
        AddressResponse created = addressService.create(CurrentUser.publicId(), request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest()
                        .path("/{id}").buildAndExpand(created.publicId()).toUri())
                .body(created);
    }

    @Operation(summary = "Replace an address")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Updated"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "404", description = "Not found"),
            @ApiResponse(responseCode = "409", description = "Concurrent modification")
    })
    @PutMapping("/{addressId}")
    public AddressResponse update(@PathVariable String addressId, @Valid @RequestBody AddressRequest request) {
        return addressService.update(CurrentUser.publicId(), addressId, request);
    }

    @Operation(summary = "Make an address the default")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Now the default"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    @PostMapping("/{addressId}/default")
    public AddressResponse setDefault(@PathVariable String addressId) {
        return addressService.setDefault(CurrentUser.publicId(), addressId);
    }

    @Operation(summary = "Delete an address", description = "If it was the default, the most recently used remaining address becomes the default.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Deleted"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    @DeleteMapping("/{addressId}")
    public ResponseEntity<Void> delete(@PathVariable String addressId) {
        addressService.delete(CurrentUser.publicId(), addressId);
        return ResponseEntity.noContent().build();
    }
}
