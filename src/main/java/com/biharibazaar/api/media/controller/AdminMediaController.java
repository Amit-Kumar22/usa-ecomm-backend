package com.biharibazaar.api.media.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.media.dto.MediaAssetResponse;
import com.biharibazaar.api.media.dto.PresignedUploadRequest;
import com.biharibazaar.api.media.dto.PresignedUploadResponse;
import com.biharibazaar.api.media.service.MediaService;
import com.biharibazaar.api.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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

@Tag(name = "Admin: media", description = "Image uploads for the catalog (JPEG, PNG, WebP)")
@RestController
@RequestMapping(ApiPaths.ADMIN + "/media")
@PreAuthorize(Role.HAS_ADMIN)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "403", description = "Requires ADMIN or SUPER_ADMIN")
})
public class AdminMediaController {

    private final MediaService mediaService;

    @Operation(summary = "Upload an image", description = "multipart/form-data with field 'file'. Max 5 MB by default.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Stored"),
            @ApiResponse(responseCode = "400", description = "Not a JPEG/PNG/WebP image, or too large"),
            @ApiResponse(responseCode = "413", description = "Request too large")
    })
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public MediaAssetResponse upload(@RequestPart("file") MultipartFile file) {
        return mediaService.upload(file);
    }

    @Operation(summary = "Get a pre-signed upload URL",
            description = "Upload directly to storage, then call /complete. The URL expires after 15 minutes by default.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Upload URL created"),
            @ApiResponse(responseCode = "400", description = "Unsupported type or size")
    })
    @PostMapping("/presigned-uploads")
    @ResponseStatus(HttpStatus.CREATED)
    public PresignedUploadResponse presign(@Valid @RequestBody PresignedUploadRequest request) {
        return mediaService.createPresignedUpload(request);
    }

    @Operation(summary = "Complete a pre-signed upload", description = "Verifies the uploaded file and marks the asset READY.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Asset ready"),
            @ApiResponse(responseCode = "400", description = "Uploaded file is not a valid image (deleted)"),
            @ApiResponse(responseCode = "404", description = "Unknown asset"),
            @ApiResponse(responseCode = "422", description = "MEDIA_NOT_READY: file not uploaded yet")
    })
    @PostMapping("/{assetId}/complete")
    public MediaAssetResponse complete(@PathVariable String assetId) {
        return mediaService.completeUpload(assetId);
    }

    @Operation(summary = "Get a media asset")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Asset"),
            @ApiResponse(responseCode = "404", description = "Unknown asset")
    })
    @GetMapping("/{assetId}")
    public MediaAssetResponse get(@PathVariable String assetId) {
        return mediaService.get(assetId);
    }
}
