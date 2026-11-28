package com.biharibazaar.api.catalog.service;

import com.biharibazaar.api.catalog.domain.Product;
import com.biharibazaar.api.catalog.domain.ProductCollection;
import com.biharibazaar.api.catalog.dto.AdminCollectionResponse;
import com.biharibazaar.api.catalog.dto.CollectionProductsRequest;
import com.biharibazaar.api.catalog.dto.CollectionRequest;
import com.biharibazaar.api.catalog.mapper.CatalogMapper;
import com.biharibazaar.api.catalog.repository.ProductCollectionRepository;
import com.biharibazaar.api.catalog.repository.ProductRepository;
import com.biharibazaar.api.common.error.FieldErrorItem;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.media.domain.MediaAsset;
import com.biharibazaar.api.media.service.MediaService;
import com.biharibazaar.api.security.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@PreAuthorize(Role.HAS_ADMIN)
public class AdminCollectionServiceImpl implements AdminCollectionService {

    private final ProductCollectionRepository collectionRepository;
    private final ProductRepository productRepository;
    private final MediaService mediaService;
    private final CatalogMapper mapper;
    private final CatalogCacheInvalidator cacheInvalidator;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public List<AdminCollectionResponse> list() {
        return collectionRepository.findByDeletedAtIsNullOrderBySortOrderAscNameAsc().stream().map(this::response).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public AdminCollectionResponse get(String publicId) {
        return response(require(publicId));
    }

    @Override
    @Transactional
    public AdminCollectionResponse create(CollectionRequest request) {
        String slug = CatalogRules.resolveSlug(request.slug(), request.name(), null, collectionRepository::existsBySlug,
                "collection");
        ProductCollection collection = new ProductCollection(slug, request.name().strip());
        apply(collection, request);
        collectionRepository.save(collection);
        cacheInvalidator.invalidateAfterCommit();
        return response(collection);
    }

    @Override
    @Transactional
    public AdminCollectionResponse update(String publicId, CollectionRequest request) {
        ProductCollection collection = require(publicId);
        collection.changeSlug(CatalogRules.resolveSlug(request.slug(), request.name(), collection.getSlug(),
                collectionRepository::existsBySlug, "collection"));
        apply(collection, request);
        cacheInvalidator.invalidateAfterCommit();
        return response(collection);
    }

    @Override
    @Transactional
    public AdminCollectionResponse replaceProducts(String publicId, CollectionProductsRequest request) {
        ProductCollection collection = require(publicId);
        List<String> wanted = new ArrayList<>(new LinkedHashSet<>(request.productIds()));
        Map<String, Product> found = productRepository.findByPublicIdInAndDeletedAtIsNull(wanted).stream()
                .collect(Collectors.toMap(Product::getPublicId, Function.identity()));
        List<FieldErrorItem> unknown = wanted.stream().filter(id -> !found.containsKey(id))
                .map(id -> new FieldErrorItem("productIds", "Unknown product " + id, "Exists")).toList();
        if (!unknown.isEmpty()) {
            throw new ValidationException("Some products do not exist.", unknown);
        }
        collection.replaceProducts(wanted.stream().map(id -> found.get(id).getId()).toList());
        cacheInvalidator.invalidateAfterCommit();
        return response(collection);
    }

    @Override
    @Transactional
    public void delete(String publicId) {
        require(publicId).softDelete(Instant.now(clock));
        cacheInvalidator.invalidateAfterCommit();
    }

    private void apply(ProductCollection collection, CollectionRequest request) {
        MediaAsset image = request.imageAssetId() == null || request.imageAssetId().isBlank()
                ? null : mediaService.requireReady(request.imageAssetId());
        collection.update(request.name().strip(), CatalogRules.blankToNull(request.description()), image,
                Boolean.TRUE.equals(request.showOnHome()), request.sortOrder() == null ? 0 : request.sortOrder(),
                request.active() == null || request.active());
    }

    private AdminCollectionResponse response(ProductCollection collection) {
        List<Long> ids = collection.getProductIds();
        Map<Long, String> publicIds = ids.isEmpty() ? Map.of() : productRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Product::getId, Product::getPublicId));
        return mapper.adminCollection(collection, ids.stream().map(publicIds::get).filter(Objects::nonNull).toList());
    }

    private ProductCollection require(String publicId) {
        return collectionRepository.findByPublicIdAndDeletedAtIsNull(publicId)
                .orElseThrow(() -> NotFoundException.of("Collection", publicId));
    }
}
