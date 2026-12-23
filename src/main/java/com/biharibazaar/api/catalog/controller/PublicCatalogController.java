package com.biharibazaar.api.catalog.controller;

import com.biharibazaar.api.catalog.dto.CategoryNodeResponse;
import com.biharibazaar.api.catalog.dto.HomeFeedResponse;
import com.biharibazaar.api.catalog.dto.ProductDetailResponse;
import com.biharibazaar.api.catalog.dto.ProductFiltersResponse;
import com.biharibazaar.api.catalog.dto.ProductSummaryResponse;
import com.biharibazaar.api.catalog.service.ProductListQuery;
import com.biharibazaar.api.catalog.service.PublicCatalogService;
import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Catalog", description = "Public storefront catalog")
@RestController
@RequestMapping(ApiPaths.PUBLIC + "/catalog")
@RequiredArgsConstructor
@SecurityRequirements
public class PublicCatalogController {

    private final PublicCatalogService catalogService;

    @Operation(summary = "Home screen feed", description = "Banners, categories, home collections and best sellers. Cached for up to 2 minutes.")
    @ApiResponse(responseCode = "200", description = "Feed")
    @GetMapping("/home")
    public HomeFeedResponse home() {
        return catalogService.homeFeed();
    }

    @Operation(summary = "Category tree", description = "Active categories, nested, in display order")
    @ApiResponse(responseCode = "200", description = "Tree")
    @GetMapping("/categories")
    public List<CategoryNodeResponse> categories() {
        return catalogService.categoryTree();
    }

    @Operation(summary = "List and search products",
            description = "Filters combine with AND; tags match any. q does prefix full-text search over name, "
                    + "descriptions and tags. Default sort: relevance with q, collection order with a collection, otherwise popular.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Page of products"),
            @ApiResponse(responseCode = "400", description = "Invalid filter or sort")
    })
    @GetMapping("/products")
    public PageResponse<ProductSummaryResponse> products(@Valid @ParameterObject ProductListQuery query) {
        return catalogService.listProducts(query);
    }

    @Operation(summary = "Filter choices", description = "Sizes, colours and fabrics of the products that match the other "
            + "filters, each with the number of products. The size, colour and fabric filters themselves are ignored, so "
            + "every choice stays visible. Use type=apparel and a category for a clothing shop page.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Choices"),
            @ApiResponse(responseCode = "400", description = "Invalid filter")
    })
    @GetMapping("/filters")
    public ProductFiltersResponse filters(@Valid @ParameterObject ProductListQuery query) {
        return catalogService.filters(query);
    }

    @Operation(summary = "Product detail", description = "Variants with prices and live stock status, images, labelling and origin")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Product"),
            @ApiResponse(responseCode = "404", description = "No such active product")
    })
    @GetMapping("/products/{slug}")
    public ProductDetailResponse product(@PathVariable String slug) {
        return catalogService.productBySlug(slug);
    }

    @Operation(summary = "Related products", description = "Same category first, then shared tags, then popularity (up to 8)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Products"),
            @ApiResponse(responseCode = "404", description = "No such active product")
    })
    @GetMapping("/products/{slug}/related")
    public List<ProductSummaryResponse> related(@PathVariable String slug) {
        return catalogService.relatedProducts(slug);
    }

    @Operation(summary = "Frequently bought together",
            description = "Up to 8 products found most often in paid orders with this one. Updated hourly. Empty for "
                    + "products nobody has bought yet: show /related instead.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Products, most often bought together first"),
            @ApiResponse(responseCode = "404", description = "No such active product")
    })
    @GetMapping("/products/{slug}/bought-together")
    public List<ProductSummaryResponse> boughtTogether(@PathVariable String slug) {
        return catalogService.boughtTogether(slug);
    }
}
