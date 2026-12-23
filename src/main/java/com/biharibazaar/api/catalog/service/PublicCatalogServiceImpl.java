package com.biharibazaar.api.catalog.service;

import com.biharibazaar.api.catalog.domain.Banner;
import com.biharibazaar.api.catalog.domain.Product;
import com.biharibazaar.api.catalog.domain.ProductCollection;
import com.biharibazaar.api.catalog.domain.ProductType;
import com.biharibazaar.api.catalog.domain.ProductVariant;
import com.biharibazaar.api.catalog.dto.BannerResponse;
import com.biharibazaar.api.catalog.dto.CategoryNodeResponse;
import com.biharibazaar.api.catalog.dto.HomeFeedResponse;
import com.biharibazaar.api.catalog.dto.ProductDetailResponse;
import com.biharibazaar.api.catalog.dto.ProductFiltersResponse;
import com.biharibazaar.api.catalog.dto.ProductSummaryResponse;
import com.biharibazaar.api.catalog.dto.RatingResponse;
import com.biharibazaar.api.catalog.dto.VariantResponse;
import com.biharibazaar.api.catalog.mapper.CatalogMapper;
import com.biharibazaar.api.catalog.repository.BannerRepository;
import com.biharibazaar.api.catalog.repository.ProductCollectionRepository;
import com.biharibazaar.api.catalog.repository.ProductRepository;
import com.biharibazaar.api.catalog.search.ProductFacets;
import com.biharibazaar.api.catalog.search.ProductSearchCriteria;
import com.biharibazaar.api.catalog.search.ProductSearchResult;
import com.biharibazaar.api.catalog.search.ProductSearchService;
import com.biharibazaar.api.catalog.search.ProductSort;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.config.CacheConfig;
import com.biharibazaar.api.inventory.service.StockAvailabilityService;
import com.biharibazaar.api.inventory.service.StockStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

/**
 * Category tree, related products and the home feed are cached; product detail is cached without
 * stock and stock status is applied per request, so availability is always current.
 */
@Service
@RequiredArgsConstructor
public class PublicCatalogServiceImpl implements PublicCatalogService {

    static final int DEFAULT_PAGE_SIZE = 20;
    static final int RELATED_LIMIT = 8;
    static final int HOME_RAIL_SIZE = 12;
    private static final String CURRENCY = "USD";

    private final CategoryTreeService categoryTreeService;
    private final ProductSearchService searchService;
    private final ProductRepository productRepository;
    private final ProductCollectionRepository collectionRepository;
    private final BannerRepository bannerRepository;
    private final StockAvailabilityService stockAvailabilityService;
    private final CatalogMapper mapper;
    private final ProductRatingSource ratings;
    private final PurchaseAffinitySource affinity;
    private final CacheManager cacheManager;
    private final Clock clock;

    @Override
    public List<CategoryNodeResponse> categoryTree() {
        return categoryTreeService.storefrontTree().roots();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ProductSummaryResponse> listProducts(ProductListQuery query) {
        int page = query.page() == null ? 0 : query.page();
        int size = query.size() == null ? DEFAULT_PAGE_SIZE : query.size();
        ProductSearchCriteria criteria = criteria(query);
        ProductSearchResult result = searchService.search(criteria, page, size);

        List<ProductSummaryResponse> content = summaries(result.productIds());
        int totalPages = (int) ((result.total() + size - 1) / size);
        return new PageResponse<>(content, page, size, result.total(), totalPages);
    }

    @Override
    @Transactional(readOnly = true)
    public ProductFiltersResponse filters(ProductListQuery query) {
        ProductFacets facets = searchService.facets(criteria(query));
        return new ProductFiltersResponse(
                facets.sizes().stream().map(v -> new ProductFiltersResponse.Choice(v.value(), null, v.count())).toList(),
                facets.colours().stream().map(v -> new ProductFiltersResponse.Choice(v.value(), v.hex(), v.count())).toList(),
                facets.fabrics().stream().map(v -> new ProductFiltersResponse.Choice(v.value(), null, v.count())).toList());
    }

    private ProductSearchCriteria criteria(ProductListQuery query) {
        CategoryTree tree = categoryTreeService.storefrontTree();
        Set<Long> categoryIds = null;
        if (query.category() != null && !query.category().isBlank()) {
            categoryIds = tree.subtreeIds(query.category().strip()).orElse(Set.of());
        }
        Long collectionId = null;
        if (query.collection() != null && !query.collection().isBlank()) {
            collectionId = collectionRepository.findBySlugAndActiveTrueAndDeletedAtIsNull(query.collection().strip())
                    .map(ProductCollection::getId).orElse(-1L);
        }
        Set<String> tags = query.tags() == null ? null : query.tags().stream()
                .map(tag -> tag.strip().toLowerCase(Locale.ROOT)).filter(tag -> !tag.isEmpty())
                .collect(Collectors.toSet());
        ProductSort sort = ProductSort.fromParameter(query.sort())
                .orElse(collectionId != null && (query.q() == null || query.q().isBlank()) ? ProductSort.FEATURED : null);
        ProductType type = query.type() == null ? null : ProductType.valueOf(query.type().toUpperCase(Locale.ROOT));
        return new ProductSearchCriteria(query.q(), categoryIds, toCents(query.minPrice()), toCents(query.maxPrice()), tags,
                query.veg(), Boolean.TRUE.equals(query.inStock()), collectionId, sort, type,
                lowered(query.sizes(), SizeOrder::normalize), lowered(query.colours(), String::strip),
                lowered(query.fabrics(), String::strip), query.gender());
    }

    private static Set<String> lowered(Set<String> values, UnaryOperator<String> clean) {
        if (values == null) {
            return null;
        }
        Set<String> result = values.stream().filter(value -> value != null && !value.isBlank())
                .map(value -> clean.apply(value).toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
        return result.isEmpty() ? null : result;
    }

    @Override
    @Transactional(readOnly = true)
    public ProductDetailResponse productBySlug(String slug) {
        CachedDetail cached = cached(CacheConfig.PRODUCT_DETAIL, slug, () -> loadDetail(slug));
        if (cached == null) {
            throw NotFoundException.of("Product", slug);
        }
        Map<Long, StockStatus> stock = stockAvailabilityService.statusByVariantId(cached.variantIds());
        List<VariantResponse> variants = new ArrayList<>();
        for (int i = 0; i < cached.detail().variants().size(); i++) {
            variants.add(cached.detail().variants().get(i)
                    .withStockStatus(stock.getOrDefault(cached.variantIds().get(i), StockStatus.OUT_OF_STOCK)));
        }
        StockStatus overall = CatalogMapper.best(variants.stream().map(VariantResponse::stockStatus).toList());
        RatingResponse rating = ratings.ratings(List.of(cached.productId())).getOrDefault(cached.productId(),
                RatingResponse.NONE);
        return cached.detail().withStock(variants, overall).withRating(rating);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductSummaryResponse> relatedProducts(String slug) {
        RelatedIds related = cached(CacheConfig.RELATED_PRODUCTS, slug, () -> {
            Product product = visibleProduct(slug);
            if (product == null) {
                return null;
            }
            return new RelatedIds(searchService.related(product.getId(), product.getCategory().getId(), RELATED_LIMIT)
                    .productIds());
        });
        if (related == null) {
            throw NotFoundException.of("Product", slug);
        }
        return summaries(related.ids());
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductSummaryResponse> boughtTogether(String slug) {
        RelatedIds together = cached(CacheConfig.BOUGHT_TOGETHER, slug, () -> {
            Product product = visibleProduct(slug);
            return product == null ? null : new RelatedIds(affinity.boughtWith(product.getId(), RELATED_LIMIT));
        });
        if (together == null) {
            throw NotFoundException.of("Product", slug);
        }
        return summaries(together.ids());
    }

    @Override
    @Transactional(readOnly = true)
    public HomeFeedResponse homeFeed() {
        return cached(CacheConfig.HOME_FEED, "home", this::buildHomeFeed);
    }

    private HomeFeedResponse buildHomeFeed() {
        Instant now = Instant.now(clock);
        List<Banner> banners = bannerRepository.findLive(now);
        List<BannerResponse> hero = banners.stream().filter(b -> b.getPlacement() == Banner.Placement.HOME_HERO)
                .map(mapper::banner).toList();
        List<BannerResponse> strip = banners.stream().filter(b -> b.getPlacement() == Banner.Placement.HOME_STRIP)
                .map(mapper::banner).toList();
        List<HomeFeedResponse.HomeCollection> collections = new ArrayList<>();
        for (ProductCollection collection
                : collectionRepository.findByActiveTrueAndShowOnHomeTrueAndDeletedAtIsNullOrderBySortOrderAscNameAsc()) {
            List<Long> ids = searchService.search(ProductSearchCriteria.inCollection(collection.getId()), 0, HOME_RAIL_SIZE)
                    .productIds();
            if (!ids.isEmpty()) {
                collections.add(new HomeFeedResponse.HomeCollection(collection.getSlug(), collection.getName(),
                        collection.getDescription(), mapper.imageUrl(collection.getImage()), summaries(ids)));
            }
        }
        List<Long> bestSellerIds = searchService.search(ProductSearchCriteria.all(ProductSort.POPULAR), 0, HOME_RAIL_SIZE)
                .productIds();
        return new HomeFeedResponse(hero, strip, categoryTree(), collections, summaries(bestSellerIds));
    }

    private CachedDetail loadDetail(String slug) {
        Product product = visibleProduct(slug);
        if (product == null) {
            return null;
        }
        CategoryTree tree = categoryTreeService.storefrontTree();
        ProductDetailResponse detail = mapper.detail(product, tree.breadcrumbs(product.getCategory().getId()));
        List<Long> variantIds = product.liveVariants().stream().map(ProductVariant::getId).toList();
        return new CachedDetail(detail, product.getId(), variantIds);
    }

    private Product visibleProduct(String slug) {
        CategoryTree tree = categoryTreeService.storefrontTree();
        return productRepository.findLiveBySlug(slug)
                .filter(Product::isVisibleOnStorefront)
                .filter(product -> tree.isVisible(product.getCategory().getId()))
                .filter(product -> !product.liveVariants().isEmpty())
                .orElse(null);
    }

    private List<ProductSummaryResponse> summaries(List<Long> orderedIds) {
        if (orderedIds.isEmpty()) {
            return List.of();
        }
        Map<Long, Product> byId = productRepository.findAllWithCategoryByIdIn(orderedIds).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        List<Product> ordered = orderedIds.stream().map(byId::get).filter(Objects::nonNull).toList();
        Collection<Long> variantIds = ordered.stream().flatMap(p -> p.liveVariants().stream())
                .map(ProductVariant::getId).toList();
        Map<Long, StockStatus> stock = stockAvailabilityService.statusByVariantId(variantIds);
        Map<Long, RatingResponse> rating = ratings.ratings(ordered.stream().map(Product::getId).toList());
        return ordered.stream().map(product -> mapper.summary(product, stock, rating)).toList();
    }

    /**
     * Read-through cache that does not store "not found" results.
     */
    @SuppressWarnings("unchecked")
    private <T> T cached(String cacheName, String key, java.util.function.Supplier<T> loader) {
        Cache cache = cacheManager.getCache(cacheName);
        if (cache == null) {
            return loader.get();
        }
        Cache.ValueWrapper hit = cache.get(key);
        if (hit != null) {
            return (T) hit.get();
        }
        T value = loader.get();
        if (value != null) {
            cache.put(key, value);
        }
        return value;
    }

    private static Long toCents(BigDecimal amount) {
        return amount == null ? null : Money.ofMajor(amount, CURRENCY).amountMinor();
    }

    record CachedDetail(ProductDetailResponse detail, Long productId, List<Long> variantIds) {
    }

    record RelatedIds(List<Long> ids) {
    }
}
