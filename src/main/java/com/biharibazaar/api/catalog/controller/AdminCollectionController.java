package com.biharibazaar.api.catalog.controller;

import com.biharibazaar.api.catalog.dto.AdminCollectionResponse;
import com.biharibazaar.api.catalog.dto.CollectionProductsRequest;
import com.biharibazaar.api.catalog.dto.CollectionRequest;
import com.biharibazaar.api.catalog.service.AdminCollectionService;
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

@Tag(name = "Admin: catalog collections")
@RestController
@RequestMapping(ApiPaths.ADMIN + "/catalog/collections")
@PreAuthorize(Role.HAS_ADMIN)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "403", description = "Requires ADMIN or SUPER_ADMIN")
})
public class AdminCollectionController {

    private final AdminCollectionService service;

    @Operation(summary = "List collections")
    @GetMapping
    public List<AdminCollectionResponse> list() {
        return service.list();
    }

    @Operation(summary = "Get a collection")
    @GetMapping("/{collectionId}")
    public AdminCollectionResponse get(@PathVariable String collectionId) {
        return service.get(collectionId);
    }

    @Operation(summary = "Create a collection")
    @ApiResponse(responseCode = "201", description = "Created")
    @PostMapping
    public ResponseEntity<AdminCollectionResponse> create(@Valid @RequestBody CollectionRequest request) {
        AdminCollectionResponse created = service.create(request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.publicId()).toUri()).body(created);
    }

    @Operation(summary = "Update a collection")
    @PutMapping("/{collectionId}")
    public AdminCollectionResponse update(@PathVariable String collectionId, @Valid @RequestBody CollectionRequest request) {
        return service.update(collectionId, request);
    }

    @Operation(summary = "Set the collection's products in display order")
    @ApiResponse(responseCode = "400", description = "Unknown product ids")
    @PutMapping("/{collectionId}/products")
    public AdminCollectionResponse products(@PathVariable String collectionId,
                                            @Valid @RequestBody CollectionProductsRequest request) {
        return service.replaceProducts(collectionId, request);
    }

    @Operation(summary = "Delete a collection", description = "Soft delete")
    @ApiResponse(responseCode = "204", description = "Deleted")
    @DeleteMapping("/{collectionId}")
    public ResponseEntity<Void> delete(@PathVariable String collectionId) {
        service.delete(collectionId);
        return ResponseEntity.noContent().build();
    }
}
