package com.biharibazaar.api.catalog.csv;

import java.util.List;
import java.util.Set;

/**
 * Column layout of the product CSV: one row per variant, with the product's columns repeated on each
 * of its rows (they may be left blank on all but the first). Lists use {@code |} as separator.
 * Masses in the nutrition columns are milligrams; prices are decimals (USD for price/compare-at,
 * INR for cost).
 */
public final class ProductCsvColumns {

    public static final String PRODUCT_SLUG = "product_slug";
    public static final String PRODUCT_NAME = "product_name";
    public static final String CATEGORY_SLUG = "category_slug";
    public static final String STATUS = "status";
    public static final String BRAND = "brand";
    public static final String SHORT_DESCRIPTION = "short_description";
    public static final String DESCRIPTION = "description";
    public static final String ORIGIN_PLACE = "origin_place";
    public static final String ORIGIN_STORY = "origin_story";
    public static final String VEG = "veg";
    public static final String TAGS = "tags";
    public static final String ALLERGENS = "allergens";
    public static final String INGREDIENTS = "ingredients";
    public static final String SERVING_SIZE = "serving_size";
    public static final String SERVINGS_PER_CONTAINER = "servings_per_container";
    public static final String CALORIES_KCAL = "calories_kcal";
    public static final String TOTAL_FAT_MG = "total_fat_mg";
    public static final String SATURATED_FAT_MG = "saturated_fat_mg";
    public static final String TRANS_FAT_MG = "trans_fat_mg";
    public static final String CHOLESTEROL_MG = "cholesterol_mg";
    public static final String SODIUM_MG = "sodium_mg";
    public static final String TOTAL_CARBOHYDRATE_MG = "total_carbohydrate_mg";
    public static final String DIETARY_FIBER_MG = "dietary_fiber_mg";
    public static final String TOTAL_SUGARS_MG = "total_sugars_mg";
    public static final String ADDED_SUGARS_MG = "added_sugars_mg";
    public static final String PROTEIN_MG = "protein_mg";
    public static final String SHELF_LIFE_DAYS = "shelf_life_days";
    public static final String STORAGE_INSTRUCTIONS = "storage_instructions";
    public static final String HS_CODE = "hs_code";
    public static final String FRAGILE = "fragile";
    public static final String SEO_TITLE = "seo_title";
    public static final String SEO_DESCRIPTION = "seo_description";
    public static final String SKU = "sku";
    public static final String VARIANT_NAME = "variant_name";
    public static final String NET_WEIGHT_G = "net_weight_g";
    public static final String SHIPPING_WEIGHT_G = "shipping_weight_g";
    public static final String LENGTH_MM = "length_mm";
    public static final String WIDTH_MM = "width_mm";
    public static final String HEIGHT_MM = "height_mm";
    public static final String PRICE_USD = "price_usd";
    public static final String COMPARE_AT_USD = "compare_at_usd";
    public static final String COST_INR = "cost_inr";
    public static final String BARCODE = "barcode";
    public static final String MAX_QTY_PER_ORDER = "max_qty_per_order";
    public static final String VARIANT_SORT_ORDER = "variant_sort_order";
    public static final String VARIANT_ACTIVE = "variant_active";

    public static final List<String> PRODUCT_COLUMNS = List.of(
            PRODUCT_SLUG, PRODUCT_NAME, CATEGORY_SLUG, STATUS, BRAND, SHORT_DESCRIPTION, DESCRIPTION, ORIGIN_PLACE,
            ORIGIN_STORY, VEG, TAGS, ALLERGENS, INGREDIENTS, SERVING_SIZE, SERVINGS_PER_CONTAINER, CALORIES_KCAL,
            TOTAL_FAT_MG, SATURATED_FAT_MG, TRANS_FAT_MG, CHOLESTEROL_MG, SODIUM_MG, TOTAL_CARBOHYDRATE_MG,
            DIETARY_FIBER_MG, TOTAL_SUGARS_MG, ADDED_SUGARS_MG, PROTEIN_MG, SHELF_LIFE_DAYS, STORAGE_INSTRUCTIONS,
            HS_CODE, FRAGILE, SEO_TITLE, SEO_DESCRIPTION);

    public static final List<String> VARIANT_COLUMNS = List.of(
            SKU, VARIANT_NAME, NET_WEIGHT_G, SHIPPING_WEIGHT_G, LENGTH_MM, WIDTH_MM, HEIGHT_MM, PRICE_USD,
            COMPARE_AT_USD, COST_INR, BARCODE, MAX_QTY_PER_ORDER, VARIANT_SORT_ORDER, VARIANT_ACTIVE);

    public static final List<String> ALL = concat(PRODUCT_COLUMNS, VARIANT_COLUMNS);

    public static final Set<String> REQUIRED = Set.of(PRODUCT_SLUG, PRODUCT_NAME, CATEGORY_SLUG, SKU, VARIANT_NAME,
            NET_WEIGHT_G, SHIPPING_WEIGHT_G, PRICE_USD);

    private ProductCsvColumns() {
    }

    private static List<String> concat(List<String> a, List<String> b) {
        java.util.ArrayList<String> all = new java.util.ArrayList<>(a);
        all.addAll(b);
        return List.copyOf(all);
    }
}
