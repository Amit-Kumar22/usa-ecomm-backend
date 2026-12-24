package com.biharibazaar.api.user.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.user.dto.ZipLookupResponse;
import com.biharibazaar.api.user.verification.AddressVerifier;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Addresses", description = "The signed-in user's US delivery addresses")
@RestController
@Validated
@RequiredArgsConstructor
public class ZipLookupController {

    private final AddressVerifier addressVerifier;

    @Operation(summary = "City and state for a ZIP code",
            description = "From USPS, to fill the address form. found=false when the ZIP is unknown or the USPS check "
                    + "is off or unavailable; then let the customer type the city and state.")
    @ApiResponse(responseCode = "200", description = "The lookup result")
    @ApiResponse(responseCode = "400", description = "Not a 5-digit ZIP")
    @ApiResponse(responseCode = "429", description = "Too many lookups; see Retry-After")
    @GetMapping(ApiPaths.PUBLIC + "/zip/{zip}")
    public ZipLookupResponse lookup(@PathVariable @Pattern(regexp = "\\d{5}", message = "must be a 5-digit ZIP")
                                    String zip) {
        return addressVerifier.lookupZip(zip);
    }
}
