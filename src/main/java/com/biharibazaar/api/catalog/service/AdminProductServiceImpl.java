package com.biharibazaar.api.catalog.service;

import com.biharibazaar.api.catalog.domain.Product;
import com.biharibazaar.api.catalog.domain.ProductImage;
import com.biharibazaar.api.catalog.domain.ProductVariant;
import com.biharibazaar.api.catalog.dto.AdminProductFilter;
import com.biharibazaar.api.catalog.dto.AdminProductResponse;
import com.biharibazaar.api.catalog.dto.AdminProductSummaryResponse;
import com.biharibazaar.api.catalog.dto.ProductImageCreateRequest;
import com.biharibazaar.api.catalog.dto.ProductImageUpdateRequest;
import com.biharibazaar.api.catalog.dto.ProductRequest;
import com.biharibazaar.api.catalog.dto.ProductStatusRequest;
import com.biharibazaar.api.catalog.dto.VariantRequest;
import com.biharibazaar.api.catalog.mapper.CatalogMapper;
import com.biharibazaar.api.catalog.repository.ProductImageRepository;
import com.biharibazaar.api.catalog.repository.ProductRepository;
import com.biharibazaar.api.catalog.repository.ProductVariantRepository;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.common.web.SortWhitelist;
import com.biharibazaar.api.security.Role;
import jakarta.persistence.criteria.Subquery;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
@PreAuthorize(Role.HAS_ADMIN)
public class AdminProductServiceImpl implements AdminProductService {

    private static final Set<String> SORTABLE = Set.of("name", "createdAt", "updatedAt", "status", "publishedAt");

    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductImageRepository imageRepository;
    private final ProductCommands commands;
    private final CatalogMapper mapper;
    private final CatalogCacheInvalidator cacheInvalidator;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminProductSummaryResponse> search(AdminProductFilter filter, Pageable pageable) {
        SortWhitelist.require(pageable.getSort(), SORTABLE);
        Specification<Product> spec = Specification.allOf(notDeleted(), matches(filter.q()),
                filter.status() == null ? null : (root, q, cb) -> cb.equal(root.get("status"), filter.status()),
                filter.categoryId() == null || filter.categoryId().isBlank() ? null
                        : (root, q, cb) -> cb.equal(root.get("category").get("publicId"), filter.categoryId()));
        return PageResponse.of(productRepository.findAll(spec, pageable), mapper::adminProductSummary);
    }

    @Override
    @Transactional(readOnly = true)
    public AdminProductResponse get(String productId) {
        return mapper.adminProduct(requireProduct(productId));
    }

    @Override
    @Transactional
    public AdminProductResponse create(ProductRequest request) {
        Product product = commands.createProduct(request);
        log.info("Product {} created ({})", product.getPublicId(), product.getSlug());
        return changed(product);
    }

    @Override
    @Transactional
    public AdminProductResponse update(String productId, ProductRequest request) {
        Product product = requireProduct(productId);
        commands.updateProduct(product, request);
        return changed(product);
    }

    @Override
    @Transactional
    public AdminProductResponse changeStatus(String productId, ProductStatusRequest request) {
        Product product = requireProduct(productId);
        commands.changeStatus(product, request.status());
        log.info("Product {} status set to {}", product.getPublicId(), request.status());
        return changed(product);
    }

    @Override
    @Transactional
    public void delete(String productId) {
        Product product = requireProduct(productId);
        product.softDelete(Instant.now(clock));
        cacheInvalidator.invalidateAfterCommit();
        log.info("Product {} deleted", product.getPublicId());
    }

    @Override
    @Transactional
    public AdminProductResponse addVariant(String productId, VariantRequest request) {
        Product product = requireProduct(productId);
        commands.addVariant(product, request);
        return changed(product);
    }

    @Override
    @Transactional
    public AdminProductResponse updateVariant(String variantId, VariantRequest request) {
        ProductVariant variant = requireVariant(variantId);
        commands.updateVariant(variant, request);
        return changed(variant.getProduct());
    }

    @Override
    @Transactional
    public AdminProductResponse deleteVariant(String variantId) {
        ProductVariant variant = requireVariant(variantId);
        commands.deleteVariant(variant);
        return changed(variant.getProduct());
    }

    @Override
    @Transactional
    public AdminProductResponse addImage(String productId, ProductImageCreateRequest request) {
        Product product = requireProduct(productId);
        commands.addImage(product, request);
        productRepository.flush();
        return changed(product);
    }

    @Override
    @Transactional
    public AdminProductResponse updateImage(String imageId, ProductImageUpdateRequest request) {
        ProductImage image = requireImage(imageId);
        commands.updateImage(image, request);
        return changed(image.getProduct());
    }

    @Override
    @Transactional
    public AdminProductResponse deleteImage(String imageId) {
        ProductImage image = requireImage(imageId);
        commands.deleteImage(image);
        return changed(image.getProduct());
    }

    private AdminProductResponse changed(Product product) {
        productRepository.flush();
        cacheInvalidator.invalidateAfterCommit();
        return mapper.adminProduct(product);
    }

    private Product requireProduct(String publicId) {
        return productRepository.findByPublicIdAndDeletedAtIsNull(publicId)
                .orElseThrow(() -> NotFoundException.of("Product", publicId));
    }

    private ProductVariant requireVariant(String publicId) {
        ProductVariant variant = variantRepository.findLiveByPublicId(publicId)
                .orElseThrow(() -> NotFoundException.of("Variant", publicId));
        if (variant.getProduct().isDeleted()) {
            throw NotFoundException.of("Variant", publicId);
        }
        return variant;
    }

    private ProductImage requireImage(String publicId) {
        ProductImage image = imageRepository.findLiveByPublicId(publicId)
                .orElseThrow(() -> NotFoundException.of("Image", publicId));
        if (image.getProduct().isDeleted()) {
            throw NotFoundException.of("Image", publicId);
        }
        return image;
    }

    private static Specification<Product> notDeleted() {
        return (root, query, cb) -> cb.isNull(root.get("deletedAt"));
    }

    private static Specification<Product> matches(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String like = "%" + text.strip().toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%")
                .replace("_", "\\_") + "%";
        return (root, query, cb) -> {
            Subquery<Long> skuMatch = query.subquery(Long.class);
            var variant = skuMatch.from(ProductVariant.class);
            skuMatch.select(variant.get("id")).where(
                    cb.equal(variant.get("product"), root),
                    cb.like(cb.lower(variant.get("sku")), like, '\\'));
            return cb.or(
                    cb.like(cb.lower(root.get("name")), like, '\\'),
                    cb.like(root.get("slug"), like, '\\'),
                    cb.exists(skuMatch));
        };
    }
}
