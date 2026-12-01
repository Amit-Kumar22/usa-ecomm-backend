package com.biharibazaar.api.issue.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.issue.dto.CreateIssueRequest;
import com.biharibazaar.api.issue.dto.IssuePhotoResponse;
import com.biharibazaar.api.issue.dto.IssueResponse;
import com.biharibazaar.api.issue.service.IssueService;
import com.biharibazaar.api.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Tag(name = "Issue reports", description = "Report damaged, wrong or missing items after delivery. Food cannot be returned.")
@RestController
@RequestMapping(ApiPaths.V1 + "/orders/{orderId}")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "404", description = "Not your order or photo")
})
public class IssueController {

    private final IssueService service;

    @Operation(summary = "1. Upload a photo", description = "multipart/form-data with the field 'file': JPEG, PNG or WebP, up to "
            + "5 MB. Only you and our staff can see it. Photos not used in a report may be removed after a day.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Saved"),
            @ApiResponse(responseCode = "400", description = "Not an image, or too large"),
            @ApiResponse(responseCode = "409", description = "ISSUE_NOT_ALLOWED: not delivered, too late, or too many photos"),
            @ApiResponse(responseCode = "413", description = "Request too large"),
            @ApiResponse(responseCode = "429", description = "Rate limited")
    })
    @PostMapping(value = "/issue-photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public IssuePhotoResponse uploadPhoto(@PathVariable String orderId, @RequestPart("file") MultipartFile file) {
        return service.uploadPhoto(CurrentUser.publicId(), orderId, file);
    }

    @Operation(summary = "Download one of your photos")
    @ApiResponse(responseCode = "200", description = "The image", content = @io.swagger.v3.oas.annotations.media.Content(
            mediaType = "image/*", schema = @Schema(type = "string", format = "binary")))
    @GetMapping("/issue-photos/{photoId}")
    public ResponseEntity<byte[]> photo(@PathVariable String orderId, @PathVariable String photoId) {
        return service.photo(CurrentUser.publicId(), orderId, photoId).toResponse();
    }

    @Operation(summary = "2. Report a problem", description = "Until reportIssuesUntil of the order. Each unit can be in one "
            + "report, unless that report was rejected.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Reported"),
            @ApiResponse(responseCode = "400", description = "Validation failed, or photos are missing"),
            @ApiResponse(responseCode = "409", description = "ISSUE_NOT_ALLOWED: not delivered, or too late"),
            @ApiResponse(responseCode = "429", description = "Rate limited")
    })
    @PostMapping("/issues")
    @ResponseStatus(HttpStatus.CREATED)
    public IssueResponse create(@PathVariable String orderId, @Valid @RequestBody CreateIssueRequest request) {
        return service.create(CurrentUser.publicId(), orderId, request);
    }

    @Operation(summary = "List an order's reports", description = "Newest first")
    @ApiResponse(responseCode = "200", description = "Reports and our answers")
    @GetMapping("/issues")
    public List<IssueResponse> list(@PathVariable String orderId) {
        return service.list(CurrentUser.publicId(), orderId);
    }
}
