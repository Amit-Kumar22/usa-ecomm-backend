package com.biharibazaar.api.catalog.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.media.domain.MediaAsset;
import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * A sellable product: food with US labelling (ingredients, allergens, nutrition), or clothing with
 * fabric, care and size details. Both carry export data (country of origin, HS code). Variants and
 * images are managed through this aggregate.
 */
@Getter
@AuditTrail
@Entity
@Table(name = "products")
public class Product extends BaseEntity {

    public static final String COUNTRY_INDIA = "IN";

    @Column(name = "slug", nullable = false, length = 120)
    private String slug;

    @Column(name = "name", nullable = false, length = 160)
    private String name;

    @Column(name = "short_description", length = 500)
    private String shortDescription;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "origin_place", length = 120)
    private String originPlace;

    @Column(name = "origin_story", columnDefinition = "TEXT")
    private String originStory;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Column(name = "brand", length = 120)
    private String brand;

    @Column(name = "veg", nullable = false)
    private boolean veg;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 16)
    private ProductStatus status;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "product_type", nullable = false, length = 16)
    private ProductType productType = ProductType.FOOD;

    @Embedded
    private ApparelInfo apparel;

    @Column(name = "seo_title", length = 160)
    private String seoTitle;

    @Column(name = "seo_description", length = 320)
    private String seoDescription;

    @Column(name = "ingredients", columnDefinition = "TEXT")
    private String ingredients;

    @Embedded
    private NutritionFacts nutrition;

    @Column(name = "shelf_life_days")
    private Integer shelfLifeDays;

    @Column(name = "storage_instructions", length = 500)
    private String storageInstructions;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "country_of_origin", nullable = false, length = 2)
    private String countryOfOrigin = COUNTRY_INDIA;

    @Column(name = "hs_code", length = 10)
    private String hsCode;

    @Column(name = "fragile", nullable = false)
    private boolean fragile;

    @Column(name = "popularity_score", nullable = false)
    private int popularityScore;

    @Column(name = "search_tags", nullable = false, length = 1000)
    private String searchTags = "";

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @ElementCollection
    @CollectionTable(name = "product_tags", joinColumns = @JoinColumn(name = "product_id"))
    @Column(name = "tag", nullable = false, length = 40)
    private Set<String> tags = new TreeSet<>();

    @ElementCollection
    @CollectionTable(name = "product_allergens", joinColumns = @JoinColumn(name = "product_id"))
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "allergen", nullable = false, length = 32)
    private Set<Allergen> allergens = EnumSet.noneOf(Allergen.class);

    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL)
    private Set<ProductVariant> variants = new LinkedHashSet<>();

    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL)
    private Set<ProductImage> images = new LinkedHashSet<>();

    protected Product() {
        // Required by JPA.
    }

    public Product(String slug, String name, Category category) {
        this.slug = Objects.requireNonNull(slug);
        this.name = Objects.requireNonNull(name);
        this.category = Objects.requireNonNull(category);
        this.status = ProductStatus.DRAFT;
    }

    public void update(ProductDetails details, Category newCategory) {
        this.name = details.name();
        this.shortDescription = details.shortDescription();
        this.description = details.description();
        this.originPlace = details.originPlace();
        this.originStory = details.originStory();
        this.category = Objects.requireNonNull(newCategory);
        this.brand = details.brand();
        this.veg = details.veg();
        this.seoTitle = details.seoTitle();
        this.seoDescription = details.seoDescription();
        this.ingredients = details.ingredients();
        this.nutrition = details.nutrition();
        this.shelfLifeDays = details.shelfLifeDays();
        this.storageInstructions = details.storageInstructions();
        this.hsCode = details.hsCode();
        this.fragile = details.fragile();
        this.productType = Objects.requireNonNull(details.productType());
        this.apparel = details.apparel();
        replaceTags(details.tags());
        this.allergens.clear();
        this.allergens.addAll(details.allergens());
    }

    public void changeSlug(String newSlug) {
        this.slug = Objects.requireNonNull(newSlug);
    }

    public void changeStatus(ProductStatus newStatus, Instant now) {
        if (newStatus == ProductStatus.ACTIVE && publishedAt == null) {
            publishedAt = now;
        }
        this.status = newStatus;
    }

    public ProductVariant addVariant(String sku) {
        ProductVariant variant = new ProductVariant(this, sku);
        variants.add(variant);
        return variant;
    }

    public ProductImage addImage(MediaAsset asset) {
        ProductImage image = new ProductImage(this, asset);
        images.add(image);
        return image;
    }

    public Set<String> getTags() {
        return Collections.unmodifiableSet(tags);
    }

    public Set<Allergen> getAllergens() {
        return Collections.unmodifiableSet(allergens);
    }

    public List<ProductVariant> liveVariants() {
        return variants.stream()
                .filter(ProductVariant::isLive)
                .sorted(Comparator.comparingInt(ProductVariant::getSortOrder).thenComparing(ProductVariant::getId,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    public List<ProductVariant> nonDeletedVariants() {
        return variants.stream()
                .filter(variant -> !variant.isDeleted())
                .sorted(Comparator.comparingInt(ProductVariant::getSortOrder).thenComparing(ProductVariant::getId,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    public List<ProductImage> liveImages() {
        return images.stream()
                .filter(image -> !image.isDeleted())
                .sorted(Comparator.comparingInt(ProductImage::getSortOrder).thenComparing(ProductImage::getId,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    public boolean isVisibleOnStorefront() {
        return status == ProductStatus.ACTIVE && deletedAt == null && category.isActive() && !category.isDeleted();
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public boolean isApparel() {
        return productType == ProductType.APPAREL;
    }

    public void softDelete(Instant now) {
        this.deletedAt = now;
        this.status = ProductStatus.ARCHIVED;
        variants.forEach(variant -> variant.softDelete(now));
    }

    private void replaceTags(Collection<String> newTags) {
        this.tags.clear();
        this.tags.addAll(newTags);
        this.searchTags = String.join(" ", new ArrayList<>(new TreeSet<>(newTags)));
    }

    /**
     * Validated, normalised product fields.
     */
    public record ProductDetails(String name, String shortDescription, String description, String originPlace,
                                 String originStory, String brand, boolean veg, String seoTitle, String seoDescription,
                                 String ingredients, NutritionFacts nutrition, Integer shelfLifeDays,
                                 String storageInstructions, String hsCode, boolean fragile, Set<String> tags,
                                 Set<Allergen> allergens, ProductType productType, ApparelInfo apparel) {
    }
}
