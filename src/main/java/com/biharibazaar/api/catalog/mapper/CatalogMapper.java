package com.biharibazaar.api.catalog.mapper;

import com.biharibazaar.api.catalog.domain.ApparelInfo;
import com.biharibazaar.api.catalog.domain.Banner;
import com.biharibazaar.api.catalog.domain.Category;
import com.biharibazaar.api.catalog.domain.NutritionFacts;
import com.biharibazaar.api.catalog.domain.Product;
import com.biharibazaar.api.catalog.domain.ProductCollection;
import com.biharibazaar.api.catalog.domain.ProductImage;
import com.biharibazaar.api.catalog.domain.ProductVariant;
import com.biharibazaar.api.catalog.dto.AdminBannerResponse;
import com.biharibazaar.api.catalog.dto.AdminCategoryResponse;
import com.biharibazaar.api.catalog.dto.AdminCollectionResponse;
import com.biharibazaar.api.catalog.dto.AdminImageResponse;
import com.biharibazaar.api.catalog.dto.AdminProductResponse;
import com.biharibazaar.api.catalog.dto.AdminProductSummaryResponse;
import com.biharibazaar.api.catalog.dto.AdminVariantResponse;
import com.biharibazaar.api.catalog.dto.ApparelDto;
import com.biharibazaar.api.catalog.dto.BannerResponse;
import com.biharibazaar.api.catalog.dto.CategoryRef;
import com.biharibazaar.api.catalog.dto.ImageResponse;
import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.catalog.dto.NutritionFactsDto;
import com.biharibazaar.api.catalog.dto.ProductDetailResponse;
import com.biharibazaar.api.catalog.dto.ProductSummaryResponse;
import com.biharibazaar.api.catalog.dto.RatingResponse;
import com.biharibazaar.api.catalog.dto.VariantResponse;
import com.biharibazaar.api.catalog.service.SizeCharts;
import com.biharibazaar.api.catalog.service.SizeOrder;
import com.biharibazaar.api.inventory.service.StockStatus;
import com.biharibazaar.api.media.domain.MediaAsset;
import com.biharibazaar.api.media.service.MediaUrlResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * Entity-to-DTO mapping for the catalog. Hand-written because image URLs come from
 * {@link MediaUrlResolver} and stock status from the inventory module. Public mappings never touch
 * {@code costPrice}.
 */
@Component
@RequiredArgsConstructor
public class CatalogMapper {

    private final MediaUrlResolver urlResolver;

    public static StockStatus best(Collection<StockStatus> statuses) {
        if (statuses.contains(StockStatus.IN_STOCK)) {
            return StockStatus.IN_STOCK;
        }
        return statuses.contains(StockStatus.LOW_STOCK) ? StockStatus.LOW_STOCK : StockStatus.OUT_OF_STOCK;
    }

    public static Optional<ProductVariant> cheapest(Product product) {
        return product.liveVariants().stream()
                .min(Comparator.comparingLong((ProductVariant v) -> v.getPrice().amountMinor())
                        .thenComparingInt(ProductVariant::getSortOrder));
    }

    // ---------------------------------------------------------------- public

    public ProductSummaryResponse summary(Product product, Map<Long, StockStatus> stock, Map<Long, RatingResponse> ratings) {
        List<ProductVariant> variants = product.liveVariants();
        ProductVariant cheapest = cheapest(product).orElse(null);
        StockStatus status = best(variants.stream()
                .map(v -> stock.getOrDefault(v.getId(), StockStatus.OUT_OF_STOCK)).toList());
        return new ProductSummaryResponse(product.getPublicId(), product.getSlug(), product.getProductType(), product.getName(),
                product.getShortDescription(), primaryImageUrl(product), product.isVeg(),
                cheapest == null ? null : MoneyResponse.of(cheapest.getPrice()),
                cheapest == null ? null : MoneyResponse.of(cheapest.getCompareAtPrice()),
                cheapest == null ? null : cheapest.getPublicId(),
                cheapest == null ? null : cheapest.getName(),
                variants.size(), status, new TreeSet<>(product.getTags()),
                ratings.getOrDefault(product.getId(), RatingResponse.NONE), sizes(variants), colours(variants));
    }

    /**
     * Detail without stock information (cacheable); stock is applied per request.
     */
    public ProductDetailResponse detail(Product product, List<CategoryRef> breadcrumbs) {
        List<ImageResponse> images = product.liveImages().stream()
                .map(image -> new ImageResponse(image.getPublicId(), urlResolver.url(image.getAsset()),
                        image.getAltText(), image.getVariant() == null ? null : image.getVariant().getPublicId()))
                .toList();
        List<VariantResponse> variants = product.liveVariants().stream()
                .map(v -> new VariantResponse(v.getPublicId(), v.getSku(), v.getName(), v.getNetWeightG(),
                        MoneyResponse.of(v.getPrice()), MoneyResponse.of(v.getCompareAtPrice()), v.getMaxQtyPerOrder(),
                        null, v.getSize(), v.getColour(), v.getColourHex()))
                .toList();
        Category category = product.getCategory();
        return new ProductDetailResponse(product.getPublicId(), product.getSlug(), product.getProductType(), product.getName(),
                product.getShortDescription(), product.getDescription(), product.getOriginPlace(),
                product.getOriginStory(), product.getBrand(), product.isVeg(),
                new CategoryRef(category.getSlug(), category.getName()), breadcrumbs,
                new TreeSet<>(product.getTags()), Set.copyOf(product.getAllergens()), product.getIngredients(),
                nutrition(product.getNutrition()), product.getShelfLifeDays(), product.getStorageInstructions(),
                product.getCountryOfOrigin(), product.isFragile(), product.getSeoTitle(), product.getSeoDescription(),
                images, variants, null, RatingResponse.NONE, apparel(product.getApparel()));
    }

    public BannerResponse banner(Banner banner) {
        return new BannerResponse(banner.getPublicId(), banner.getTitle(), banner.getSubtitle(),
                urlResolver.url(banner.getImage()), banner.getPlacement(), banner.getLinkType(), banner.getLinkTarget());
    }

    public String imageUrl(MediaAsset asset) {
        return urlResolver.url(asset);
    }

    // ---------------------------------------------------------------- admin

    public AdminCategoryResponse adminCategory(Category category) {
        return new AdminCategoryResponse(category.getPublicId(), category.getSlug(), category.getName(),
                category.getDescription(), category.getParent() == null ? null : category.getParent().getPublicId(),
                assetId(category.getImage()), urlResolver.url(category.getImage()), category.getSortOrder(),
                category.isActive(), category.getCreatedAt(), category.getUpdatedAt());
    }

    public AdminProductResponse adminProduct(Product product) {
        List<AdminVariantResponse> variants = product.nonDeletedVariants().stream().map(this::adminVariant).toList();
        List<AdminImageResponse> images = product.liveImages().stream().map(this::adminImage).toList();
        return new AdminProductResponse(product.getPublicId(), product.getSlug(), product.getName(), product.getStatus(),
                product.getProductType(),
                product.getCategory().getPublicId(), product.getCategory().getName(), product.getShortDescription(),
                product.getDescription(), product.getOriginPlace(), product.getOriginStory(), product.getBrand(),
                product.isVeg(), product.getSeoTitle(), product.getSeoDescription(), product.getIngredients(),
                nutrition(product.getNutrition()), product.getShelfLifeDays(), product.getStorageInstructions(),
                product.getCountryOfOrigin(), product.getHsCode(), product.isFragile(), new TreeSet<>(product.getTags()),
                Set.copyOf(product.getAllergens()), apparel(product.getApparel()), product.getPopularityScore(),
                product.getPublishedAt(), variants,
                images, product.getCreatedAt(), product.getUpdatedAt());
    }

    public AdminProductSummaryResponse adminProductSummary(Product product) {
        ProductVariant cheapest = cheapest(product).orElse(null);
        return new AdminProductSummaryResponse(product.getPublicId(), product.getSlug(), product.getName(),
                product.getStatus(), product.getProductType(), product.getCategory().getName(),
                product.nonDeletedVariants().size(),
                cheapest == null ? null : MoneyResponse.of(cheapest.getPrice()), product.getUpdatedAt());
    }

    public AdminVariantResponse adminVariant(ProductVariant v) {
        return new AdminVariantResponse(v.getPublicId(), v.getSku(), v.getName(), v.getNetWeightG(), v.getShippingWeightG(),
                v.getLengthMm(), v.getWidthMm(), v.getHeightMm(), MoneyResponse.of(v.getPrice()),
                MoneyResponse.of(v.getCompareAtPrice()), MoneyResponse.of(v.getCostPrice()), v.getBarcode(),
                v.getMaxQtyPerOrder(), v.getSortOrder(), v.isActive(), v.getSize(), v.getColour(), v.getColourHex(),
                v.getCreatedAt(), v.getUpdatedAt());
    }

    public AdminImageResponse adminImage(ProductImage image) {
        return new AdminImageResponse(image.getPublicId(), image.getAsset().getPublicId(), urlResolver.url(image.getAsset()),
                image.getVariant() == null ? null : image.getVariant().getPublicId(), image.getAltText(), image.getSortOrder());
    }

    public AdminCollectionResponse adminCollection(ProductCollection collection, List<String> productPublicIds) {
        return new AdminCollectionResponse(collection.getPublicId(), collection.getSlug(), collection.getName(),
                collection.getDescription(), assetId(collection.getImage()), urlResolver.url(collection.getImage()),
                collection.isShowOnHome(), collection.getSortOrder(), collection.isActive(), productPublicIds,
                collection.getCreatedAt(), collection.getUpdatedAt());
    }

    public AdminBannerResponse adminBanner(Banner banner, Instant now) {
        return new AdminBannerResponse(banner.getPublicId(), banner.getTitle(), banner.getSubtitle(),
                assetId(banner.getImage()), urlResolver.url(banner.getImage()), banner.getPlacement(), banner.getLinkType(),
                banner.getLinkTarget(), banner.getSortOrder(), banner.getStartsAt(), banner.getEndsAt(), banner.isActive(),
                banner.isLive(now), banner.getCreatedAt(), banner.getUpdatedAt());
    }

    // ---------------------------------------------------------------- shared

    public static ApparelDto apparel(ApparelInfo a) {
        if (a == null) {
            return null;
        }
        return new ApparelDto(a.getGender(), a.getFabric(), a.getFabricComposition(), a.getWorkType(), a.getSetContents(),
                a.getStitchType(), a.getCareInstructions(), SizeCharts.fromJson(a.getSizeChart()));
    }

    /**
     * Distinct sizes of the given variants, smallest first.
     */
    public static List<String> sizes(List<ProductVariant> variants) {
        return variants.stream().map(ProductVariant::getSize).filter(Objects::nonNull).distinct()
                .sorted(SizeOrder.COMPARATOR).toList();
    }

    /**
     * Distinct colours of the given variants, in variant order.
     */
    public static List<ProductSummaryResponse.ColourSwatch> colours(List<ProductVariant> variants) {
        Map<String, ProductSummaryResponse.ColourSwatch> byName = new LinkedHashMap<>();
        variants.stream().filter(v -> v.getColour() != null).forEach(v -> byName.putIfAbsent(
                v.getColour().toLowerCase(Locale.ROOT), new ProductSummaryResponse.ColourSwatch(v.getColour(), v.getColourHex())));
        return List.copyOf(byName.values());
    }

    public static NutritionFactsDto nutrition(NutritionFacts n) {
        if (n == null) {
            return null;
        }
        return new NutritionFactsDto(n.getServingSize(), n.getServingsPerContainer(), n.getCaloriesKcal(), n.getTotalFatMg(),
                n.getSaturatedFatMg(), n.getTransFatMg(), n.getCholesterolMg(), n.getSodiumMg(), n.getTotalCarbohydrateMg(),
                n.getDietaryFiberMg(), n.getTotalSugarsMg(), n.getAddedSugarsMg(), n.getProteinMg());
    }

    public static NutritionFacts nutrition(NutritionFactsDto d) {
        if (d == null) {
            return null;
        }
        return new NutritionFacts(blankToNull(d.servingSize()), blankToNull(d.servingsPerContainer()), d.caloriesKcal(),
                d.totalFatMg(), d.saturatedFatMg(), d.transFatMg(), d.cholesterolMg(), d.sodiumMg(), d.totalCarbohydrateMg(),
                d.dietaryFiberMg(), d.totalSugarsMg(), d.addedSugarsMg(), d.proteinMg());
    }

    public String primaryImageUrl(Product product) {
        List<ProductImage> images = product.liveImages();
        return images.stream().filter(image -> image.getVariant() == null).findFirst()
                .or(() -> images.stream().findFirst())
                .map(image -> urlResolver.url(image.getAsset()))
                .orElse(null);
    }

    /**
     * The variant's own image, otherwise the product's primary image.
     */
    public String variantImageUrl(ProductVariant variant) {
        return variant.getProduct().liveImages().stream()
                .filter(image -> variant.equals(image.getVariant())).findFirst()
                .map(image -> urlResolver.url(image.getAsset()))
                .orElseGet(() -> primaryImageUrl(variant.getProduct()));
    }

    private static String assetId(MediaAsset asset) {
        return asset == null ? null : asset.getPublicId();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
