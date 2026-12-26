package com.biharibazaar.api.catalog.controller;

import com.biharibazaar.api.catalog.ai.ProductDraftService;
import com.biharibazaar.api.catalog.dto.AiDraftStatusResponse;
import com.biharibazaar.api.catalog.dto.DraftRewriteRequest;
import com.biharibazaar.api.catalog.dto.DraftRewriteResponse;
import com.biharibazaar.api.catalog.dto.ProductDraftRequest;
import com.biharibazaar.api.catalog.dto.ProductDraftResponse;
import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Admin: catalog AI drafts", description = "Fill the product form from photos and notes with AI")
@RestController
@RequestMapping(ApiPaths.ADMIN + "/catalog/products/ai-draft")
@PreAuthorize(Role.HAS_ADMIN)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "403", description = "Requires ADMIN or SUPER_ADMIN")
})
public class AdminProductDraftController {

    private final ProductDraftService service;

    @Operation(summary = "Is AI drafting available, and with which AI?", description = "Lets the admin console "
            + "show or hide the \"Fill with AI\" button and offer a choice of AI (send its `id` as `provider`).")
    @GetMapping
    public AiDraftStatusResponse status() {
        return service.status();
    }

    @Operation(summary = "Suggest product details from photos and notes",
            description = "Upload the photos through the media API first, then send their ids with a few lines of "
                    + "notes, and optionally `provider` (GEMINI or CLAUDE). Returns suggestions for the product form; nothing is saved. Prices, cost, stock "
                    + "and expiry are never suggested; weights and box sizes are estimates. `compliance` lists US "
                    + "import and labelling points and `fieldSources` says which values were read and which are "
                    + "guesses. For food, include a photo of the pack label so ingredients and "
                    + "nutrition can be read. Usually 10-40 seconds; up to about 90 when the backup model is used.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Suggestions; check `warnings`"),
            @ApiResponse(responseCode = "400", description = "Validation failed (too many photos; the chosen AI is "
                    + "not set up: code AiProvider; or the AI would not read them: code AiBlocked)"),
            @ApiResponse(responseCode = "404", description = "Media asset not found"),
            @ApiResponse(responseCode = "422", description = "MEDIA_NOT_READY"),
            @ApiResponse(responseCode = "429", description = "Daily draft limit used up, or the AI service is busy"),
            @ApiResponse(responseCode = "503", description = "AI drafts are not set up, or the AI service failed")
    })
    @PostMapping
    public ProductDraftResponse draft(@Valid @RequestBody ProductDraftRequest request) {
        return service.draft(request);
    }

    @Operation(summary = "Rewrite one field with AI",
            description = "Rewrites the name, short description, description, SEO title, SEO description or tags "
                    + "from what the form already holds, following an optional instruction such as \"make it "
                    + "shorter\". No photos are sent, so it takes a few seconds. Returns up to 3 options (or tags); "
                    + "nothing is saved. Counts towards the daily AI limit.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Options to choose from"),
            @ApiResponse(responseCode = "400", description = "Validation failed (no field; the chosen AI is not set "
                    + "up: code AiProvider; or the AI would not read the text: code AiBlocked)"),
            @ApiResponse(responseCode = "429", description = "Daily AI limit used up, or the AI service is busy"),
            @ApiResponse(responseCode = "503", description = "AI drafts are not set up, or the AI service failed")
    })
    @PostMapping("/rewrite")
    public DraftRewriteResponse rewrite(@Valid @RequestBody DraftRewriteRequest request) {
        return service.rewrite(request);
    }
}
