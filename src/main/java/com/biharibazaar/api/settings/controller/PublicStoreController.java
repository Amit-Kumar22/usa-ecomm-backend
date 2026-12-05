package com.biharibazaar.api.settings.controller;

import com.biharibazaar.api.cms.dto.StaticPageResponse;
import com.biharibazaar.api.cms.dto.StaticPageSummaryResponse;
import com.biharibazaar.api.cms.service.StaticPageService;
import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.settings.dto.StoreInfoResponse;
import com.biharibazaar.api.settings.service.StoreSettingsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Public: store", description = "Store information and static pages")
@RestController
@RequestMapping(ApiPaths.PUBLIC)
@RequiredArgsConstructor
@SecurityRequirements
public class PublicStoreController {

    private final StoreSettingsService service;
    private final StaticPageService pages;

    @Operation(summary = "Store information", description = "Support contacts, minimum order and free shipping threshold")
    @ApiResponse(responseCode = "200", description = "The information")
    @GetMapping("/store")
    public StoreInfoResponse store() {
        return service.publicInfo();
    }

    @Operation(summary = "Published pages", description = "For footer links")
    @ApiResponse(responseCode = "200", description = "Slugs and titles")
    @GetMapping("/pages")
    public List<StaticPageSummaryResponse> pages() {
        return pages.listPublished();
    }

    @Operation(summary = "A published page", description = "The body is Markdown")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The page"),
            @ApiResponse(responseCode = "404", description = "Not found or not published")
    })
    @GetMapping("/pages/{slug}")
    public StaticPageResponse page(@Parameter(description = "about, shipping-policy, refund-policy, privacy-policy or terms")
                                   @PathVariable String slug) {
        return pages.getPublished(slug);
    }
}
