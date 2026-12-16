package com.biharibazaar.api.catalog.ai;

import com.biharibazaar.api.catalog.domain.Allergen;
import com.biharibazaar.api.catalog.domain.Gender;
import com.biharibazaar.api.catalog.domain.ProductType;
import com.biharibazaar.api.catalog.domain.StitchType;
import com.biharibazaar.api.catalog.dto.ApparelDto;
import com.biharibazaar.api.catalog.dto.NutritionFactsDto;
import com.biharibazaar.api.catalog.dto.ProductDraftResponse;
import com.biharibazaar.api.catalog.service.CatalogRules;
import com.biharibazaar.api.catalog.service.SizeOrder;
import com.biharibazaar.api.common.error.ApiException;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Turns an AI answer into safe form suggestions: trims text to the form's limits, drops values that would
 * fail validation, keeps food and clothing fields apart and never trusts a category id that was not offered.
 * AI output is untrusted input; nothing here throws on bad values, they are dropped with a warning instead.
 */
final class ProductDraftSanitizer {

    private static final Pattern HS_CODE = Pattern.compile("^\\d{4}\\.?\\d{2}(\\.?\\d{2}){0,2}$");
    private static final Pattern SIZE = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9 ./-]{0,19}$");
    private static final Pattern HEX = Pattern.compile("^#[0-9A-Fa-f]{6}$");
    private static final Pattern CONTROL = Pattern.compile("[\\p{Cntrl}&&[^\\n\\t]]");
    private static final int MAX_TAGS = 20;
    private static final int MAX_VARIANTS = 30;
    private static final int MAX_CHECKS = 8;

    private ProductDraftSanitizer() {
    }

    static ProductDraftResponse sanitize(JsonNode ai, ProductType requestedType, Set<String> categoryIds,
                                         List<String> mediaAssetIds, String generatedBy) {
        List<String> warnings = new ArrayList<>();
        ProductType type = requestedType != null ? requestedType : productType(ai.path("productType").asText(""));
        boolean apparel = type == ProductType.APPAREL;

        String name = text(ai, "name", 160);
        String categoryId = text(ai, "categoryId", 36);
        if (categoryId == null || !categoryIds.contains(categoryId)) {
            categoryId = null;
            warnings.add("Choose a category; none was suggested.");
        }

        String hsCode = text(ai, "hsCode", 13);
        if (hsCode != null && !HS_CODE.matcher(hsCode).matches()) {
            hsCode = null;
        }
        if (hsCode != null) {
            boolean foodCode = CatalogRules.isFoodHsCode(hsCode.replace(".", ""));
            if (foodCode == apparel) {
                hsCode = null;
            }
        }
        warnings.add(hsCode == null ? "Fill in the HS code; it is needed before publishing."
                : "Confirm the suggested HS code " + hsCode + " with your customs agent.");

        Boolean veg = null;
        String ingredients = null;
        NutritionFactsDto nutrition = null;
        Integer shelfLifeDays = null;
        String storageInstructions = null;
        Set<Allergen> allergens = EnumSet.noneOf(Allergen.class);
        ApparelDto apparelDto = null;
        if (apparel) {
            apparelDto = apparel(ai.path("apparel"), warnings);
        } else {
            JsonNode vegNode = ai.path("veg");
            veg = vegNode.isBoolean() ? vegNode.asBoolean() : null;
            ingredients = text(ai, "ingredients", 5000);
            nutrition = ai.path("nutritionFromLabel").asBoolean(false) ? nutrition(ai.path("nutrition")) : null;
            shelfLifeDays = integer(ai.path("shelfLifeDays"), 1, 3650);
            storageInstructions = text(ai, "storageInstructions", 500);
            for (JsonNode value : ai.path("allergens")) {
                allergen(value.asText("")).ifPresent(allergens::add);
            }
            if (ingredients == null) {
                warnings.add("Add the ingredients from the pack label.");
            } else {
                warnings.add("Check the ingredients and allergens against the pack label.");
            }
            if (nutrition == null) {
                warnings.add("No nutrition label was read; fill in the Nutrition Facts panel.");
            } else if (!complete(nutrition)) {
                warnings.add("Some nutrition values could not be read; complete them from the label.");
            }
            if (shelfLifeDays == null) {
                warnings.add("Fill in the shelf life.");
            }
        }

        List<ProductDraftResponse.Variant> variants = variants(ai.path("variants"), apparel);
        if (variants.isEmpty()) {
            warnings.add(apparel ? "Add at least one size." : "Add at least one pack size.");
        }

        JsonNode altTexts = ai.path("imageAltTexts");
        List<ProductDraftResponse.Image> images = new ArrayList<>();
        for (int i = 0; i < mediaAssetIds.size(); i++) {
            String alt = clean(altTexts.path(i).asText(null), 255);
            if (alt == null) {
                alt = name;
            }
            images.add(new ProductDraftResponse.Image(mediaAssetIds.get(i), alt));
        }

        int checks = 0;
        for (JsonNode check : ai.path("checks")) {
            String note = clean(check.asText(null), 200);
            if (note != null && checks < MAX_CHECKS) {
                warnings.add(note);
                checks++;
            }
        }
        JsonNode fragile = ai.path("fragile");
        return new ProductDraftResponse(type, name, categoryId, text(ai, "shortDescription", 500),
                text(ai, "description", 20000), text(ai, "originPlace", 120), text(ai, "brand", 120), veg,
                text(ai, "seoTitle", 160), text(ai, "seoDescription", 320), ingredients, nutrition, shelfLifeDays,
                storageInstructions, hsCode, fragile.isBoolean() ? fragile.asBoolean() : null, tags(ai.path("tags")),
                allergens, apparelDto, variants, images, List.copyOf(warnings), generatedBy);
    }

    private static ProductType productType(String value) {
        return "APPAREL".equalsIgnoreCase(value.strip()) ? ProductType.APPAREL : ProductType.FOOD;
    }

    private static ApparelDto apparel(JsonNode node, List<String> warnings) {
        String composition = text(node, "fabricComposition", 200);
        String care = text(node, "careInstructions", 500);
        if (composition == null) {
            warnings.add("Fill in the fabric composition (for example 100% silk); it is needed before publishing.");
        }
        if (care == null) {
            warnings.add("Fill in the care instructions; they are needed before publishing.");
        }
        return new ApparelDto(enumValue(Gender.class, node.path("gender").asText("")), text(node, "fabric", 80),
                composition, text(node, "workType", 120), text(node, "setContents", 200),
                enumValue(StitchType.class, node.path("stitchType").asText("")), care, null);
    }

    private static NutritionFactsDto nutrition(JsonNode node) {
        if (!node.isObject()) {
            return null;
        }
        return new NutritionFactsDto(text(node, "servingSize", 64), text(node, "servingsPerContainer", 32),
                integer(node.path("caloriesKcal"), 0, 100_000), integer(node.path("totalFatMg"), 0, 10_000_000),
                integer(node.path("saturatedFatMg"), 0, 10_000_000), integer(node.path("transFatMg"), 0, 10_000_000),
                integer(node.path("cholesterolMg"), 0, 10_000_000), integer(node.path("sodiumMg"), 0, 10_000_000),
                integer(node.path("totalCarbohydrateMg"), 0, 10_000_000), integer(node.path("dietaryFiberMg"), 0, 10_000_000),
                integer(node.path("totalSugarsMg"), 0, 10_000_000), integer(node.path("addedSugarsMg"), 0, 10_000_000),
                integer(node.path("proteinMg"), 0, 10_000_000));
    }

    private static boolean complete(NutritionFactsDto n) {
        return n.servingSize() != null && n.servingsPerContainer() != null && n.caloriesKcal() != null
                && n.totalFatMg() != null && n.saturatedFatMg() != null && n.transFatMg() != null
                && n.cholesterolMg() != null && n.sodiumMg() != null && n.totalCarbohydrateMg() != null
                && n.dietaryFiberMg() != null && n.totalSugarsMg() != null && n.addedSugarsMg() != null
                && n.proteinMg() != null;
    }

    private static List<ProductDraftResponse.Variant> variants(JsonNode nodes, boolean apparel) {
        List<ProductDraftResponse.Variant> variants = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (JsonNode node : nodes) {
            if (variants.size() == MAX_VARIANTS) {
                break;
            }
            String name = text(node, "name", 80);
            if (!apparel) {
                if (name != null && seen.add(name.toLowerCase(Locale.ROOT))) {
                    variants.add(new ProductDraftResponse.Variant(name, null, null, null));
                }
                continue;
            }
            String size = text(node, "size", 20);
            if (size == null || !SIZE.matcher(size).matches()) {
                continue;
            }
            size = SizeOrder.normalize(size);
            String colour = text(node, "colour", 40);
            String hex = text(node, "colourHex", 7);
            hex = hex != null && HEX.matcher(hex).matches() ? hex.toUpperCase(Locale.ROOT) : null;
            String key = size.toLowerCase(Locale.ROOT) + "|" + (colour == null ? "" : colour.toLowerCase(Locale.ROOT));
            if (seen.add(key)) {
                variants.add(new ProductDraftResponse.Variant(name, size, colour, colour == null ? null : hex));
            }
        }
        if (apparel) {
            variants.sort((a, b) -> SizeOrder.COMPARATOR.compare(a.size(), b.size()));
        }
        return variants;
    }

    private static Set<String> tags(JsonNode nodes) {
        Set<String> tags = new TreeSet<>();
        for (JsonNode node : nodes) {
            if (tags.size() == MAX_TAGS) {
                break;
            }
            String value = clean(node.asText(null), 40);
            if (value == null) {
                continue;
            }
            try {
                tags.addAll(CatalogRules.normalizeTags(List.of(value)));
            } catch (ApiException ex) {
                // Not a valid tag; skip it.
            }
        }
        return tags;
    }

    private static java.util.Optional<Allergen> allergen(String value) {
        return java.util.Optional.ofNullable(enumValue(Allergen.class, value));
    }

    private static <E extends Enum<E>> E enumValue(Class<E> type, String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(type, value.strip().toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_'));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static Integer integer(JsonNode node, int min, int max) {
        if (!node.isNumber()) {
            return null;
        }
        long value = Math.round(node.asDouble());
        return value < min || value > max ? null : (int) value;
    }

    private static String text(JsonNode parent, String field, int maxLength) {
        JsonNode node = parent.path(field);
        return node.isTextual() ? clean(node.asText(), maxLength) : null;
    }

    private static String clean(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        String cleaned = CONTROL.matcher(value).replaceAll("").strip();
        if (cleaned.isEmpty() || "null".equalsIgnoreCase(cleaned)) {
            return null;
        }
        if (cleaned.length() > maxLength) {
            cleaned = cleaned.substring(0, maxLength).strip();
        }
        return cleaned;
    }
}
