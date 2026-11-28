package com.biharibazaar.api.catalog.controller;

import com.biharibazaar.api.catalog.dto.AdminCategoryResponse;
import com.biharibazaar.api.catalog.dto.CategoryRequest;
import com.biharibazaar.api.catalog.service.AdminCategoryService;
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

@Tag(name = "Admin: catalog categories")
@RestController
@RequestMapping(ApiPaths.ADMIN + "/catalog/categories")
@PreAuthorize(Role.HAS_ADMIN)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "403", description = "Requires ADMIN or SUPER_ADMIN")
})
public class AdminCategoryController {

    private final AdminCategoryService service;

    @Operation(summary = "List categories (flat, including inactive)")
    @GetMapping
    public List<AdminCategoryResponse> list() {
        return service.list();
    }

    @Operation(summary = "Get a category")
    @ApiResponse(responseCode = "404", description = "Not found")
    @GetMapping("/{categoryId}")
    public AdminCategoryResponse get(@PathVariable String categoryId) {
        return service.get(categoryId);
    }

    @Operation(summary = "Create a category")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Created"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "409", description = "SLUG_ALREADY_EXISTS")
    })
    @PostMapping
    public ResponseEntity<AdminCategoryResponse> create(@Valid @RequestBody CategoryRequest request) {
        AdminCategoryResponse created = service.create(request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.publicId()).toUri()).body(created);
    }

    @Operation(summary = "Update a category")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Updated"),
            @ApiResponse(responseCode = "400", description = "Validation failed (e.g. parent cycle)"),
            @ApiResponse(responseCode = "404", description = "Not found"),
            @ApiResponse(responseCode = "409", description = "SLUG_ALREADY_EXISTS or concurrent modification")
    })
    @PutMapping("/{categoryId}")
    public AdminCategoryResponse update(@PathVariable String categoryId, @Valid @RequestBody CategoryRequest request) {
        return service.update(categoryId, request);
    }

    @Operation(summary = "Delete a category", description = "Soft delete. Refused while it has sub-categories or products.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Deleted"),
            @ApiResponse(responseCode = "409", description = "CATEGORY_NOT_EMPTY")
    })
    @DeleteMapping("/{categoryId}")
    public ResponseEntity<Void> delete(@PathVariable String categoryId) {
        service.delete(categoryId);
        return ResponseEntity.noContent().build();
    }
}
