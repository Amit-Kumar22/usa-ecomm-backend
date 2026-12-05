package com.biharibazaar.api.review.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.review.domain.ReviewStatus;
import com.biharibazaar.api.review.dto.AdminReviewResponse;
import com.biharibazaar.api.review.dto.RejectReviewRequest;
import com.biharibazaar.api.review.service.AdminReviewService;
import com.biharibazaar.api.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Admin: reviews", description = "Moderate customer reviews. Approved reviews become public and count in the "
        + "product's rating. ADMIN, SUPER_ADMIN and SUPPORT.")
@RestController
@Validated
@RequestMapping(ApiPaths.ADMIN + "/reviews")
@PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not signed in"),
        @ApiResponse(responseCode = "403", description = "Wrong role")
})
public class AdminReviewController {

    private final AdminReviewService service;

    @Operation(summary = "List reviews", description = "PENDING reviews are listed oldest first, others newest first")
    @ApiResponse(responseCode = "200", description = "A page of reviews")
    @GetMapping
    public PageResponse<AdminReviewResponse> list(
            @RequestParam(required = false) ReviewStatus status,
            @Parameter(description = "Product publicId") @RequestParam(required = false) String productId,
            @RequestParam(required = false) @Min(1) @Max(5) Integer rating,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.list(status, productId, rating, page, size);
    }

    @Operation(summary = "Get a review")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The review"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    @GetMapping("/{reviewId}")
    public AdminReviewResponse get(@PathVariable String reviewId) {
        return service.get(reviewId);
    }

    @Operation(summary = "View a review photo")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The image"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    @GetMapping("/{reviewId}/photos/{photoId}")
    public ResponseEntity<byte[]> photo(@PathVariable String reviewId, @PathVariable String photoId) {
        return service.photo(reviewId, photoId).toResponse();
    }

    @Operation(summary = "Approve a review", description = "It becomes public and counts in the rating. The author is "
            + "told. Repeating it changes nothing.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Approved"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    @PostMapping("/{reviewId}/approve")
    public AdminReviewResponse approve(@PathVariable String reviewId) {
        return service.approve(reviewId);
    }

    @Operation(summary = "Reject a review", description = "Hides it, also when it was approved before. The author sees "
            + "the reason and may edit it.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Rejected"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    @PostMapping("/{reviewId}/reject")
    public AdminReviewResponse reject(@PathVariable String reviewId, @Valid @RequestBody RejectReviewRequest request) {
        return service.reject(reviewId, request);
    }
}
