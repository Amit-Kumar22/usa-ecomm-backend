package com.biharibazaar.api.catalog.service;

import com.biharibazaar.api.catalog.domain.Category;
import com.biharibazaar.api.catalog.domain.Product;
import com.biharibazaar.api.catalog.dto.RatingResponse;
import com.biharibazaar.api.catalog.domain.ProductVariant;
import com.biharibazaar.api.catalog.dto.ProductSummaryResponse;
import com.biharibazaar.api.catalog.mapper.CatalogMapper;
import com.biharibazaar.api.catalog.repository.ProductRepository;
import com.biharibazaar.api.catalog.repository.ProductVariantRepository;
import com.biharibazaar.api.inventory.service.StockAvailabilityService;
import com.biharibazaar.api.inventory.service.StockStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The catalog's read API for other modules. Always reads the database, never the storefront caches,
 * so prices and visibility are current.
 */
@Service
@RequiredArgsConstructor
public class StorefrontCatalog {

    private final ProductVariantRepository variantRepository;
    private final ProductRepository productRepository;
    private final StockAvailabilityService stockAvailabilityService;
    private final CatalogMapper mapper;
    private final ProductRatingSource ratings;

    /**
     * Includes hidden and deleted variants (with {@code purchasable=false}) so they can still be named.
     */
    @Transactional(readOnly = true)
    public Map<Long, StorefrontVariant> variantsByIds(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return variantRepository.findAllWithProductByIdIn(ids).stream()
                .map(this::toVariant)
                .collect(Collectors.toMap(StorefrontVariant::id, Function.identity()));
    }

    @Transactional(readOnly = true)
    public Optional<StorefrontVariant> variantByPublicId(String publicId) {
        return variantRepository.findLiveByPublicId(publicId).map(this::toVariant);
    }

    @Transactional(readOnly = true)
    public Optional<Long> visibleProductId(String publicId) {
        return productRepository.findByPublicIdAndDeletedAtIsNull(publicId)
                .filter(StorefrontCatalog::isVisible)
                .map(Product::getId);
    }

    /**
     * Product cards by product id; deleted products are left out.
     */
    @Transactional(readOnly = true)
    public Map<Long, ProductCard> cards(Collection<Long> productIds) {
        if (productIds.isEmpty()) {
            return Map.of();
        }
        List<Product> products = productRepository.findAllWithCategoryByIdIn(productIds).stream()
                .filter(product -> !product.isDeleted()).toList();
        List<Long> variantIds = products.stream().flatMap(product -> product.liveVariants().stream())
                .map(ProductVariant::getId).toList();
        Map<Long, StockStatus> stock = stockAvailabilityService.statusByVariantId(variantIds);
        Map<Long, RatingResponse> rating = ratings.ratings(products.stream().map(Product::getId).toList());
        return products.stream().collect(Collectors.toMap(Product::getId, product -> new ProductCard(
                mapper.summary(product, stock, rating), isVisible(product) && !product.liveVariants().isEmpty())));
    }

    private StorefrontVariant toVariant(ProductVariant variant) {
        Product product = variant.getProduct();
        Set<Long> categoryIds = new LinkedHashSet<>();
        for (Category category = product.getCategory(); category != null && categoryIds.add(category.getId()); ) {
            category = category.getParent();
        }
        return new StorefrontVariant(variant.getId(), variant.getPublicId(), variant.getSku(), variant.getName(),
                product.getId(), product.getPublicId(), product.getSlug(), product.getName(),
                mapper.variantImageUrl(variant), variant.getPrice(), variant.getCompareAtPrice(),
                variant.getNetWeightG(), variant.getShippingWeightG(), variant.getLengthMm(), variant.getWidthMm(), variant.getHeightMm(),
                product.getHsCode(), product.getCountryOfOrigin(), variant.getMaxQtyPerOrder(), categoryIds,
                variant.isLive() && isVisible(product),
                product.getApparel() == null ? null : product.getApparel().getFabricComposition(), product.isApparel());
    }

    private static boolean isVisible(Product product) {
        if (!product.isVisibleOnStorefront()) {
            return false;
        }
        Set<Long> seen = new HashSet<>();
        for (Category category = product.getCategory(); category != null && seen.add(category.getId());
             category = category.getParent()) {
            if (!category.isActive() || category.isDeleted()) {
                return false;
            }
        }
        return true;
    }

    /**
     * @param available false when the product is currently hidden or has nothing to sell
     */
    public record ProductCard(ProductSummaryResponse product, boolean available) {
    }
}
