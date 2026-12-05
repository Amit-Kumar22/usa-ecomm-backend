package com.biharibazaar.api.cms.controller;

import com.biharibazaar.api.cms.dto.StaticPageRequest;
import com.biharibazaar.api.cms.dto.StaticPageResponse;
import com.biharibazaar.api.cms.dto.StaticPageSummaryResponse;
import com.biharibazaar.api.cms.service.StaticPageService;
import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Admin: pages", description = "About, shipping policy, refund policy, privacy policy and terms, in Markdown. "
        + "Roles: ADMIN, SUPER_ADMIN")
@RestController
@RequestMapping(ApiPaths.ADMIN + "/pages")
@PreAuthorize(Role.HAS_ADMIN)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "403", description = "Requires ADMIN or SUPER_ADMIN")
})
public class AdminStaticPageController {

    private final StaticPageService service;

    @Operation(summary = "List the pages", description = "All five, also those not written yet (exists=false)")
    @ApiResponse(responseCode = "200", description = "The pages")
    @GetMapping
    public List<StaticPageSummaryResponse> list() {
        return service.list();
    }

    @Operation(summary = "Get a page")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The page"),
            @ApiResponse(responseCode = "404", description = "Unknown slug, or not written yet")
    })
    @GetMapping("/{slug}")
    public StaticPageResponse get(@Parameter(description = "about, shipping-policy, refund-policy, privacy-policy or terms")
                                  @PathVariable String slug) {
        return service.get(slug);
    }

    @Operation(summary = "Write or change a page", description = "published=true makes it public at once")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Saved"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "404", description = "Unknown slug")
    })
    @PutMapping("/{slug}")
    public StaticPageResponse save(@PathVariable String slug, @Valid @RequestBody StaticPageRequest request) {
        return service.save(slug, request);
    }
}
