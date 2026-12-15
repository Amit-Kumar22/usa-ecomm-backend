package com.biharibazaar.api.catalog.service;

import com.biharibazaar.api.catalog.domain.ApparelInfo;
import com.biharibazaar.api.catalog.domain.Category;
import com.biharibazaar.api.catalog.domain.Product;
import com.biharibazaar.api.catalog.domain.ProductImage;
import com.biharibazaar.api.catalog.domain.ProductStatus;
import com.biharibazaar.api.catalog.domain.ProductType;
import com.biharibazaar.api.catalog.domain.ProductVariant;
import com.biharibazaar.api.catalog.dto.ApparelDto;
import com.biharibazaar.api.catalog.dto.ProductImageCreateRequest;
import com.biharibazaar.api.catalog.dto.ProductImageUpdateRequest;
import com.biharibazaar.api.catalog.dto.ProductRequest;
import com.biharibazaar.api.catalog.dto.VariantRequest;
import com.biharibazaar.api.catalog.mapper.CatalogMapper;
import com.biharibazaar.api.catalog.repository.CategoryRepository;
import com.biharibazaar.api.catalog.repository.ProductRepository;
import com.biharibazaar.api.catalog.repository.ProductVariantRepository;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.FieldErrorItem;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.media.domain.MediaAsset;
import com.biharibazaar.api.media.service.MediaService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Product, variant and image write rules, shared by the admin API and the CSV import so both enforce
 * exactly the same validation. Runs inside the caller's transaction.
 */
@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class ProductCommands {

    public static final String SELLING_CURRENCY = "USD";
    public static final String COST_CURRENCY = "INR";
    static final int DEFAULT_MAX_QTY = 10;

    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final CategoryRepository categoryRepository;
    private final MediaService mediaService;
    private final Clock clock;

    public Product createProduct(ProductRequest request) {
        Category category = requireCategory(request.categoryId());
        String slug = CatalogRules.resolveSlug(request.slug(), request.name(), null, productRepository::existsBySlug, "product");
        Product product = new Product(slug, request.name().strip(), category);
        product.update(details(request, null), category);
        return productRepository.save(product);
    }

    public void updateProduct(Product product, ProductRequest request) {
        Category category = requireCategory(request.categoryId());
        product.changeSlug(CatalogRules.resolveSlug(request.slug(), request.name(), product.getSlug(),
                productRepository::existsBySlug, "product"));
        product.update(details(request, product), category);
        if (product.getStatus() == ProductStatus.ACTIVE) {
            requirePublishable(product);
        }
    }

    /**
     * ACTIVE requires the product to pass {@link #publishProblems(Product)}.
     */
    public void changeStatus(Product product, ProductStatus status) {
        if (status == ProductStatus.ACTIVE) {
            requirePublishable(product);
        }
        product.changeStatus(status, Instant.now(clock));
    }

    public ProductVariant addVariant(Product product, VariantRequest request) {
        String sku = normalizeSku(request.sku());
        requireSkuFree(sku, null);
        requireBarcodeFree(CatalogRules.blankToNull(request.barcode()), null);
        ProductVariant.VariantDetails details = variantDetails(product, null, sku, request);
        ProductVariant variant = product.addVariant(sku);
        variant.update(details);
        variantRepository.save(variant);
        return variant;
    }

    public void updateVariant(ProductVariant variant, VariantRequest request) {
        String sku = normalizeSku(request.sku());
        requireSkuFree(sku, variant);
        requireBarcodeFree(CatalogRules.blankToNull(request.barcode()), variant);
        variant.update(variantDetails(variant.getProduct(), variant, sku, request));
        Product product = variant.getProduct();
        if (product.getStatus() == ProductStatus.ACTIVE) {
            requirePublishable(product);
        }
    }

    public void deleteVariant(ProductVariant variant) {
        variant.softDelete(Instant.now(clock));
        Product product = variant.getProduct();
        if (product.getStatus() == ProductStatus.ACTIVE) {
            requirePublishable(product);
        }
    }

    public ProductImage addImage(Product product, ProductImageCreateRequest request) {
        MediaAsset asset = mediaService.requireReady(request.mediaAssetId());
        ProductImage image = product.addImage(asset);
        image.update(variantOf(product, request.variantId()), request.altText().strip(),
                request.sortOrder() == null ? product.liveImages().size() : request.sortOrder());
        return image;
    }

    public void updateImage(ProductImage image, ProductImageUpdateRequest request) {
        image.update(variantOf(image.getProduct(), request.variantId()), request.altText().strip(),
                request.sortOrder() == null ? image.getSortOrder() : request.sortOrder());
    }

    public void deleteImage(ProductImage image) {
        image.softDelete(Instant.now(clock));
        Product product = image.getProduct();
        if (product.getStatus() == ProductStatus.ACTIVE) {
            requirePublishable(product);
        }
    }

    /**
     * What a product needs before it can be sold in the US: an active category, at least one active
     * variant and image, a short description and an HS code for customs. Food also needs FDA labelling
     * (ingredients and a complete Nutrition Facts panel) and a shelf life; clothing needs its fibre
     * content, care instructions and a size on every active variant.
     */
    public List<FieldErrorItem> publishProblems(Product product) {
        List<FieldErrorItem> problems = new ArrayList<>();
        Category category = product.getCategory();
        if (!category.isActive() || category.isDeleted()) {
            problems.add(new FieldErrorItem("categoryId", "Category must be active", "ActiveCategory"));
        }
        if (product.liveVariants().isEmpty()) {
            problems.add(new FieldErrorItem("variants", "At least one active variant is required", "Required"));
        }
        if (product.liveImages().isEmpty()) {
            problems.add(new FieldErrorItem("images", "At least one image is required", "Required"));
        }
        if (product.getShortDescription() == null) {
            problems.add(new FieldErrorItem("shortDescription", "Required for publishing", "Required"));
        }
        if (product.getHsCode() == null) {
            problems.add(new FieldErrorItem("hsCode", "Required for customs declarations", "Required"));
        }
        if (product.isApparel()) {
            apparelProblems(product, problems);
        } else {
            foodProblems(product, problems);
        }
        return problems;
    }

    private static void foodProblems(Product product, List<FieldErrorItem> problems) {
        if (product.getIngredients() == null) {
            problems.add(new FieldErrorItem("ingredients", "Required for US food labelling", "Required"));
        }
        if (product.getNutrition() == null || !product.getNutrition().isComplete()) {
            problems.add(new FieldErrorItem("nutrition", "A complete Nutrition Facts panel is required for US food labelling",
                    "Required"));
        }
        if (product.getShelfLifeDays() == null) {
            problems.add(new FieldErrorItem("shelfLifeDays", "Required for publishing", "Required"));
        }
    }

    private static void apparelProblems(Product product, List<FieldErrorItem> problems) {
        ApparelInfo apparel = product.getApparel();
        if (apparel == null || apparel.getFabricComposition() == null) {
            problems.add(new FieldErrorItem("apparel.fabricComposition", "Fibre content is required for clothing labels and "
                    + "customs", "Required"));
        }
        if (apparel == null || apparel.getCareInstructions() == null) {
            problems.add(new FieldErrorItem("apparel.careInstructions", "Required for clothing", "Required"));
        }
        if (product.getHsCode() != null && CatalogRules.isFoodHsCode(product.getHsCode())) {
            problems.add(new FieldErrorItem("hsCode", "This is a food HS code (chapters 01-24); clothing is usually in "
                    + "chapters 50-63", "ApparelHsCode"));
        }
        if (product.liveVariants().stream().anyMatch(variant -> variant.getSize() == null)) {
            problems.add(new FieldErrorItem("variants", "Every active variant needs a size", "Required"));
        }
    }

    public void requirePublishable(Product product) {
        List<FieldErrorItem> problems = publishProblems(product);
        if (!problems.isEmpty()) {
            throw new ValidationException(ErrorCode.PRODUCT_NOT_PUBLISHABLE,
                    "The product cannot be active until these are fixed.", problems);
        }
    }

    public Category requireCategory(String publicId) {
        return categoryRepository.findByPublicIdAndDeletedAtIsNull(publicId)
                .orElseThrow(() -> ValidationException.ofField("categoryId", "Unknown category " + publicId, "Exists"));
    }

    public static String normalizeSku(String sku) {
        return sku.strip().toUpperCase(Locale.ROOT);
    }

    /**
     * @param current the product being updated, or {@code null} when creating one. An update that leaves
     *                out the type or the clothing details keeps the current ones.
     */
    private Product.ProductDetails details(ProductRequest r, Product current) {
        ProductType type = r.productType() != null ? r.productType()
                : current != null ? current.getProductType() : ProductType.FOOD;
        boolean apparel = type == ProductType.APPAREL;
        ApparelInfo apparelInfo = !apparel ? null
                : r.apparel() != null ? apparelInfo(r.apparel())
                : current != null ? current.getApparel() : null;
        return new Product.ProductDetails(r.name().strip(), CatalogRules.blankToNull(r.shortDescription()),
                CatalogRules.blankToNull(r.description()), CatalogRules.blankToNull(r.originPlace()),
                CatalogRules.blankToNull(r.originStory()), CatalogRules.blankToNull(r.brand()),
                !apparel && (r.veg() == null || r.veg()), CatalogRules.blankToNull(r.seoTitle()),
                CatalogRules.blankToNull(r.seoDescription()), apparel ? null : CatalogRules.blankToNull(r.ingredients()),
                apparel ? null : CatalogMapper.nutrition(r.nutrition()), apparel ? null : r.shelfLifeDays(),
                apparel ? null : CatalogRules.blankToNull(r.storageInstructions()),
                CatalogRules.normalizeHsCode(r.hsCode()), Boolean.TRUE.equals(r.fragile()),
                CatalogRules.normalizeTags(r.tags()),
                apparel || r.allergens() == null || r.allergens().isEmpty()
                        ? EnumSet.noneOf(com.biharibazaar.api.catalog.domain.Allergen.class) : EnumSet.copyOf(r.allergens()),
                type, apparelInfo);
    }

    private static ApparelInfo apparelInfo(ApparelDto d) {
        return new ApparelInfo(d.gender(), CatalogRules.blankToNull(d.fabric()), CatalogRules.blankToNull(d.fabricComposition()),
                CatalogRules.blankToNull(d.workType()), CatalogRules.blankToNull(d.setContents()), d.stitchType(),
                CatalogRules.blankToNull(d.careInstructions()), SizeCharts.toJson(d.sizeChart(), "apparel.sizeChart"));
    }

    /**
     * @param current the variant being updated, or {@code null} when adding one
     */
    private ProductVariant.VariantDetails variantDetails(Product product, ProductVariant current, String sku,
                                                         VariantRequest r) {
        List<FieldErrorItem> errors = new ArrayList<>();
        if (r.shippingWeightG() < r.netWeightG()) {
            errors.add(new FieldErrorItem("shippingWeightG", "must be at least the net weight", "Weight"));
        }
        Money price = Money.ofMajor(r.price(), SELLING_CURRENCY);
        Money compareAt = r.compareAtPrice() == null ? null : Money.ofMajor(r.compareAtPrice(), SELLING_CURRENCY);
        if (compareAt != null && !compareAt.isGreaterThan(price)) {
            errors.add(new FieldErrorItem("compareAtPrice", "must be greater than the price", "CompareAt"));
        }
        String size = null;
        String colour = null;
        String colourHex = null;
        if (product.isApparel()) {
            size = r.size() != null ? SizeOrder.normalize(r.size()) : current == null ? null : current.getSize();
            colour = r.colour() != null ? CatalogRules.blankToNull(r.colour()) : current == null ? null : current.getColour();
            colourHex = r.colourHex() != null ? CatalogRules.blankToNull(r.colourHex()) : current == null ? null
                    : current.getColourHex();
            colourHex = colourHex == null ? null : colourHex.toUpperCase(Locale.ROOT);
            if (size == null) {
                errors.add(new FieldErrorItem("size", "is required for clothing", "Required"));
            } else {
                requireUniqueSizeAndColour(product, current, size, colour, errors);
            }
        } else if (r.size() != null || CatalogRules.blankToNull(r.colour()) != null
                || CatalogRules.blankToNull(r.colourHex()) != null) {
            errors.add(new FieldErrorItem("size", "size and colour are only for clothing products", "ApparelOnly"));
        }
        String name = CatalogRules.blankToNull(r.name());
        if (name == null && size != null) {
            name = colour == null ? size : size + " / " + colour;
        }
        if (name == null) {
            errors.add(new FieldErrorItem("name", "must not be blank", "NotBlank"));
        }
        BigDecimal cost = r.costPrice();
        CatalogRules.throwIfAny(errors);
        return new ProductVariant.VariantDetails(sku, name, r.netWeightG(), r.shippingWeightG(),
                r.lengthMm(), r.widthMm(), r.heightMm(), price, compareAt,
                cost == null ? null : Money.ofMajor(cost, COST_CURRENCY), CatalogRules.blankToNull(r.barcode()),
                r.maxQtyPerOrder() == null ? DEFAULT_MAX_QTY : r.maxQtyPerOrder(),
                r.sortOrder() == null ? 0 : r.sortOrder(), r.active() == null || r.active(), size, colour, colourHex);
    }

    private static void requireUniqueSizeAndColour(Product product, ProductVariant self, String size, String colour,
                                                   List<FieldErrorItem> errors) {
        boolean taken = product.nonDeletedVariants().stream()
                .filter(other -> !other.equals(self))
                .anyMatch(other -> size.equalsIgnoreCase(String.valueOf(other.getSize()))
                        && Objects.equals(lower(colour), lower(other.getColour())));
        if (taken) {
            errors.add(new FieldErrorItem("size", "another variant already has this size and colour", "Unique"));
        }
    }

    private static String lower(String value) {
        return value == null ? null : value.toLowerCase(Locale.ROOT);
    }

    private void requireSkuFree(String sku, ProductVariant self) {
        variantRepository.findBySku(sku)
                .filter(existing -> !existing.equals(self))
                .ifPresent(existing -> {
                    throw new ConflictException(ErrorCode.SKU_ALREADY_EXISTS, "SKU " + sku + " is already in use.");
                });
    }

    private void requireBarcodeFree(String barcode, ProductVariant self) {
        if (barcode == null) {
            return;
        }
        variantRepository.findByBarcode(barcode)
                .filter(existing -> !existing.equals(self))
                .ifPresent(existing -> {
                    throw new ConflictException("Barcode " + barcode + " is already used by SKU " + existing.getSku() + ".");
                });
    }

    private static ProductVariant variantOf(Product product, String variantPublicId) {
        if (variantPublicId == null || variantPublicId.isBlank()) {
            return null;
        }
        return product.nonDeletedVariants().stream()
                .filter(v -> Objects.equals(v.getPublicId(), variantPublicId))
                .findFirst()
                .orElseThrow(() -> NotFoundException.of("Variant", variantPublicId));
    }
}
