package com.biharibazaar.api.review.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.review.dto.MyReviewResponse;
import com.biharibazaar.api.review.dto.ReviewEligibilityResponse;
import com.biharibazaar.api.review.dto.ReviewPhotoResponse;
import com.biharibazaar.api.review.dto.ReviewRequest;
import com.biharibazaar.api.review.dto.ReviewableProductResponse;
import com.biharibazaar.api.review.service.ReviewService;
import com.biharibazaar.api.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import com.biharibazaar.api.review.service.ReviewVoteService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Tag(name = "Customer: reviews", description = "Only customers with a DELIVERED order containing the product can review "
        + "it, once per product. New and edited reviews are PENDING until a moderator approves them.")
@RestController
@Validated
@RequestMapping(ApiPaths.V1 + "/me")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not signed in")
})
public class ReviewController {

    private final ReviewService service;
    private final ReviewVoteService votes;

    @Operation(summary = "List my reviews", description = "Every status, newest first")
    @ApiResponse(responseCode = "200", description = "A page of reviews")
    @GetMapping("/reviews")
    public PageResponse<MyReviewResponse> mine(@RequestParam(defaultValue = "0") @Min(0) int page,
                                               @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.mine(CurrentUser.publicId(), page, size);
    }

    @Operation(summary = "Products I can review", description = "Delivered products without a review yet, most "
            + "recent first, at most 20")
    @ApiResponse(responseCode = "200", description = "Products")
    @GetMapping("/reviewable-products")
    public List<ReviewableProductResponse> reviewable() {
        return service.reviewable(CurrentUser.publicId());
    }

    @Operation(summary = "Can I review this product?", description = "Use it to show or hide the \"Write a review\" button")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The answer"),
            @ApiResponse(responseCode = "404", description = "Product not found")
    })
    @GetMapping("/reviews/eligibility")
    public ReviewEligibilityResponse eligibility(
            @Parameter(description = "Product publicId") @RequestParam @NotBlank @Size(max = 36) String productId) {
        return service.eligibility(CurrentUser.publicId(), productId.strip());
    }

    @Operation(summary = "Upload a review photo", description = "JPEG, PNG or WebP. Upload first, then send the photoId "
            + "in the review. Photos not used within a day are deleted.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Uploaded"),
            @ApiResponse(responseCode = "400", description = "Empty, too large or not an image"),
            @ApiResponse(responseCode = "409", description = "REVIEW_NOT_ALLOWED: too many unused photos")
    })
    @PostMapping(value = "/review-photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewPhotoResponse uploadPhoto(@RequestPart("file") MultipartFile file) {
        return service.uploadPhoto(CurrentUser.publicId(), file);
    }

    @Operation(summary = "View my review photo", description = "Any of my photos, also before approval")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The image"),
            @ApiResponse(responseCode = "404", description = "Not your photo")
    })
    @GetMapping("/review-photos/{photoId}")
    public ResponseEntity<byte[]> photo(@PathVariable String photoId) {
        return service.photo(CurrentUser.publicId(), photoId).toResponse();
    }

    @Operation(summary = "Write a review", description = "productId is required. It is PENDING until approved. Writing "
            + "again after deleting your review is allowed.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Submitted for moderation"),
            @ApiResponse(responseCode = "400", description = "Validation failed or unknown photo"),
            @ApiResponse(responseCode = "403", description = "REVIEW_NOT_ALLOWED: no delivered order with this product"),
            @ApiResponse(responseCode = "404", description = "Product not found"),
            @ApiResponse(responseCode = "409", description = "REVIEW_ALREADY_EXISTS: edit it instead")
    })
    @PostMapping("/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    public MyReviewResponse create(@Valid @RequestBody ReviewRequest request) {
        return service.create(CurrentUser.publicId(), request);
    }

    @Operation(summary = "Edit my review", description = "Send the full review, with every photoId to keep. It goes back "
            + "to PENDING and leaves the public list until approved again.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Saved and waiting for moderation"),
            @ApiResponse(responseCode = "400", description = "Validation failed or unknown photo"),
            @ApiResponse(responseCode = "404", description = "Not your review")
    })
    @PutMapping("/reviews/{reviewId}")
    public MyReviewResponse update(@PathVariable String reviewId, @Valid @RequestBody ReviewRequest request) {
        return service.update(CurrentUser.publicId(), reviewId, request);
    }

    @Operation(summary = "Delete my review", description = "Its photos are deleted too")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Deleted"),
            @ApiResponse(responseCode = "404", description = "Not your review")
    })
    @DeleteMapping("/reviews/{reviewId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String reviewId) {
        service.delete(CurrentUser.publicId(), reviewId);
    }

    @Operation(summary = "Mark a review as helpful", description = "Approved reviews of others only. Repeating it changes "
            + "nothing. The public review shows helpfulCount")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Counted"),
            @ApiResponse(responseCode = "404", description = "No such public review"),
            @ApiResponse(responseCode = "422", description = "Your own review")
    })
    @PutMapping("/helpful-reviews/{reviewId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markHelpful(@PathVariable String reviewId) {
        votes.markHelpful(CurrentUser.publicId(), reviewId);
    }

    @Operation(summary = "Take back my helpful vote", description = "Does nothing when there was no vote")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Removed"),
            @ApiResponse(responseCode = "404", description = "No such public review")
    })
    @DeleteMapping("/helpful-reviews/{reviewId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unmarkHelpful(@PathVariable String reviewId) {
        votes.unmarkHelpful(CurrentUser.publicId(), reviewId);
    }

    @Operation(summary = "Reviews of a product I found helpful", description = "Review ids, to show the button as pressed")
    @ApiResponse(responseCode = "200", description = "Review ids")
    @GetMapping("/helpful-reviews")
    public List<String> myHelpful(@Parameter(description = "Product slug") @RequestParam String product) {
        return votes.myHelpfulReviewIds(CurrentUser.publicId(), product);
    }
}
