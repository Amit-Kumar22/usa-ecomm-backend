package com.biharibazaar.api.catalog.controller;

import com.biharibazaar.api.catalog.dto.AdminProductFilter;
import com.biharibazaar.api.catalog.dto.AdminProductResponse;
import com.biharibazaar.api.catalog.dto.AdminProductSummaryResponse;
import com.biharibazaar.api.catalog.dto.ProductImageCreateRequest;
import com.biharibazaar.api.catalog.dto.ProductImageUpdateRequest;
import com.biharibazaar.api.catalog.dto.ProductRequest;
import com.biharibazaar.api.catalog.dto.ProductStatusRequest;
import com.biharibazaar.api.catalog.dto.VariantRequest;
import com.biharibazaar.api.catalog.service.AdminProductService;
import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@Tag(name = "Admin: catalog products", description = "Products, variants and images")
@RestController
@RequestMapping(ApiPaths.ADMIN + "/catalog")
@PreAuthorize(Role.HAS_ADMIN)
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "403", description = "Requires ADMIN or SUPER_ADMIN")
})
public class AdminProductController {

    private final AdminProductService service;

    @Operation(summary = "Search products", description = "Sortable by name, createdAt, updatedAt, status, publishedAt")
    @GetMapping("/products")
    public PageResponse<AdminProductSummaryResponse> search(
            @Valid @ParameterObject AdminProductFilter filter,
            @ParameterObject @PageableDefault(size = 20, sort = "updatedAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.search(filter, pageable);
    }

    @Operation(summary = "Get a product with variants (including cost price) and images")
    @ApiResponse(responseCode = "404", description = "Not found")
    @GetMapping("/products/{productId}")
    public AdminProductResponse get(@PathVariable String productId) {
        return service.get(productId);
    }

    @Operation(summary = "Create a product", description = "Created as DRAFT. Add variants and images, then set status ACTIVE.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Created"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "409", description = "SLUG_ALREADY_EXISTS")
    })
    @PostMapping("/products")
    public ResponseEntity<AdminProductResponse> create(@Valid @RequestBody ProductRequest request) {
        AdminProductResponse created = service.create(request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.publicId()).toUri()).body(created);
    }

    @Operation(summary = "Replace a product's details")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Updated"),
            @ApiResponse(responseCode = "422", description = "PRODUCT_NOT_PUBLISHABLE (an ACTIVE product would no longer qualify)")
    })
    @PutMapping("/products/{productId}")
    public AdminProductResponse update(@PathVariable String productId, @Valid @RequestBody ProductRequest request) {
        return service.update(productId, request);
    }

    @Operation(summary = "Change status", description = "ACTIVE requires an active category, at least one active variant "
            + "and one image, ingredients, a complete Nutrition Facts panel, shelf life and an HS code.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Status changed"),
            @ApiResponse(responseCode = "422", description = "PRODUCT_NOT_PUBLISHABLE with fieldErrors listing what is missing")
    })
    @PutMapping("/products/{productId}/status")
    public AdminProductResponse status(@PathVariable String productId, @Valid @RequestBody ProductStatusRequest request) {
        return service.changeStatus(productId, request);
    }

    @Operation(summary = "Delete a product", description = "Soft delete; the product is archived and its slug stays reserved.")
    @ApiResponse(responseCode = "204", description = "Deleted")
    @DeleteMapping("/products/{productId}")
    public ResponseEntity<Void> delete(@PathVariable String productId) {
        service.delete(productId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Add a variant")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Product with the new variant"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "409", description = "SKU_ALREADY_EXISTS")
    })
    @PostMapping("/products/{productId}/variants")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminProductResponse addVariant(@PathVariable String productId, @Valid @RequestBody VariantRequest request) {
        return service.addVariant(productId, request);
    }

    @Operation(summary = "Update a variant")
    @PutMapping("/variants/{variantId}")
    public AdminProductResponse updateVariant(@PathVariable String variantId, @Valid @RequestBody VariantRequest request) {
        return service.updateVariant(variantId, request);
    }

    @Operation(summary = "Delete a variant", description = "Soft delete")
    @DeleteMapping("/variants/{variantId}")
    public AdminProductResponse deleteVariant(@PathVariable String variantId) {
        return service.deleteVariant(variantId);
    }

    @Operation(summary = "Attach an uploaded image", description = "Upload first via /admin/media, then attach the asset here")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Product with the new image"),
            @ApiResponse(responseCode = "422", description = "MEDIA_NOT_READY")
    })
    @PostMapping("/products/{productId}/images")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminProductResponse addImage(@PathVariable String productId, @Valid @RequestBody ProductImageCreateRequest request) {
        return service.addImage(productId, request);
    }

    @Operation(summary = "Update an image (alt text, order, variant)")
    @PutMapping("/images/{imageId}")
    public AdminProductResponse updateImage(@PathVariable String imageId, @Valid @RequestBody ProductImageUpdateRequest request) {
        return service.updateImage(imageId, request);
    }

    @Operation(summary = "Remove an image")
    @DeleteMapping("/images/{imageId}")
    public AdminProductResponse deleteImage(@PathVariable String imageId) {
        return service.deleteImage(imageId);
    }
}
