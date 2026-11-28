package com.biharibazaar.api.catalog.controller;

import com.biharibazaar.api.catalog.dto.AdminBannerResponse;
import com.biharibazaar.api.catalog.dto.BannerRequest;
import com.biharibazaar.api.catalog.service.AdminBannerService;
import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

@Tag(name = "Admin: home banners")
@RestController
@RequestMapping(ApiPaths.ADMIN + "/catalog/banners")
@PreAuthorize(Role.HAS_ADMIN)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "403", description = "Requires ADMIN or SUPER_ADMIN")
})
public class AdminBannerController {

    private final AdminBannerService service;

    @Operation(summary = "List banners", description = "Includes scheduled and expired banners; 'live' tells whether it shows now")
    @GetMapping
    public List<AdminBannerResponse> list() {
        return service.list();
    }

    @Operation(summary = "Get a banner")
    @GetMapping("/{bannerId}")
    public AdminBannerResponse get(@PathVariable String bannerId) {
        return service.get(bannerId);
    }

    @Operation(summary = "Create a banner")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Created"),
            @ApiResponse(responseCode = "400", description = "Invalid link target or schedule"),
            @ApiResponse(responseCode = "422", description = "MEDIA_NOT_READY")
    })
    @PostMapping
    public ResponseEntity<AdminBannerResponse> create(@Valid @RequestBody BannerRequest request) {
        AdminBannerResponse created = service.create(request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.publicId()).toUri()).body(created);
    }

    @Operation(summary = "Update a banner")
    @PutMapping("/{bannerId}")
    public AdminBannerResponse update(@PathVariable String bannerId, @Valid @RequestBody BannerRequest request) {
        return service.update(bannerId, request);
    }

    @Operation(summary = "Delete a banner", description = "Soft delete")
    @ApiResponse(responseCode = "204", description = "Deleted")
    @DeleteMapping("/{bannerId}")
    public ResponseEntity<Void> delete(@PathVariable String bannerId) {
        service.delete(bannerId);
        return ResponseEntity.noContent().build();
    }
}
