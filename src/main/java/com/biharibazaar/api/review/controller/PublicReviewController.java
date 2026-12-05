package com.biharibazaar.api.review.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.review.dto.PublicReviewResponse;
import com.biharibazaar.api.review.dto.RatingSummaryResponse;
import com.biharibazaar.api.review.service.PublicReviewService;
import com.biharibazaar.api.review.service.ReviewSort;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Catalog: reviews", description = "Approved reviews by verified buyers")
@RestController
@Validated
@RequestMapping(ApiPaths.PUBLIC)
@RequiredArgsConstructor
@SecurityRequirements
public class PublicReviewController {

    private final PublicReviewService service;

    @Operation(summary = "Reviews of a product", description = "Approved reviews only")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "A page of reviews"),
            @ApiResponse(responseCode = "404", description = "Product not found")
    })
    @GetMapping("/catalog/products/{slug}/reviews")
    public PageResponse<PublicReviewResponse> list(
            @PathVariable String slug,
            @Parameter(description = "Only reviews with this many stars") @RequestParam(required = false) @Min(1) @Max(5) Integer rating,
            @RequestParam(defaultValue = "NEWEST") ReviewSort sort,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size) {
        return service.list(slug, rating, sort, page, size);
    }

    @Operation(summary = "Rating summary of a product", description = "Average, count and stars distribution")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The summary"),
            @ApiResponse(responseCode = "404", description = "Product not found")
    })
    @GetMapping("/catalog/products/{slug}/rating")
    public RatingSummaryResponse rating(@PathVariable String slug) {
        return service.rating(slug);
    }

    @Operation(summary = "Photo of an approved review")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The image"),
            @ApiResponse(responseCode = "404", description = "Not found or not approved")
    })
    @GetMapping("/review-photos/{photoId}")
    public ResponseEntity<byte[]> photo(@PathVariable String photoId) {
        return service.photo(photoId).toResponse();
    }
}
