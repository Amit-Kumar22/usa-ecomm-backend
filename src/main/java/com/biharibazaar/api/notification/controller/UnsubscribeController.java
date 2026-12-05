package com.biharibazaar.api.notification.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.ApiResponse;
import com.biharibazaar.api.notification.dto.UnsubscribeRequest;
import com.biharibazaar.api.notification.service.NotificationPreferenceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Public: unsubscribe", description = "Marketing emails link to the storefront page {STOREFRONT_URL}/unsubscribe"
        + "?token=…, which calls this API. No sign-in is needed.")
@RestController
@Validated
@RequestMapping(ApiPaths.PUBLIC + "/notifications/unsubscribe")
@SecurityRequirements
@RequiredArgsConstructor
public class UnsubscribeController {

    private final NotificationPreferenceService service;

    @Operation(summary = "Unsubscribe from marketing email", description = "Switches marketing email off at once. Order "
            + "emails continue. Repeating it changes nothing.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Unsubscribed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
                    description = "INVALID_UNSUBSCRIBE_TOKEN or validation failed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "Rate limited")
    })
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ApiResponse unsubscribe(@Valid @RequestBody UnsubscribeRequest request) {
        service.unsubscribe(request.token());
        return ApiResponse.of("You will no longer receive marketing emails.");
    }

    @Operation(summary = "One-click unsubscribe (RFC 8058)", description = "Called by mail apps from the List-Unsubscribe "
            + "header of marketing emails, with the body List-Unsubscribe=One-Click. Not for the website.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Unsubscribed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
                    description = "INVALID_UNSUBSCRIBE_TOKEN")
    })
    @PostMapping(value = "/one-click", consumes = {MediaType.APPLICATION_FORM_URLENCODED_VALUE,
            MediaType.MULTIPART_FORM_DATA_VALUE})
    public ResponseEntity<Void> oneClick(
            @Parameter(description = "The token from the List-Unsubscribe address")
            @RequestParam("token") @NotBlank @Size(max = 128) String token) {
        service.unsubscribe(token);
        return ResponseEntity.ok().build();
    }
}
