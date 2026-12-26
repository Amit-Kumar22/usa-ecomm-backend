package com.biharibazaar.api.catalog.ai;

import com.biharibazaar.api.catalog.domain.Allergen;
import com.biharibazaar.api.catalog.domain.Gender;
import com.biharibazaar.api.catalog.domain.ProductType;
import com.biharibazaar.api.catalog.domain.StitchType;
import com.biharibazaar.api.catalog.dto.ApparelDto;
import com.biharibazaar.api.catalog.dto.DraftFieldSource;
import com.biharibazaar.api.catalog.dto.DraftRewriteField;
import com.biharibazaar.api.catalog.dto.DraftRewriteResponse;
import com.biharibazaar.api.catalog.dto.NutritionFactsDto;
import com.biharibazaar.api.catalog.dto.ProductDraftResponse;
import com.biharibazaar.api.catalog.service.CatalogRules;
import com.biharibazaar.api.catalog.service.SizeOrder;
import com.biharibazaar.api.common.error.ApiException;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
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
    private static final Pattern PACK_WEIGHT = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(kg|kgs|g|gm|gms|gram|grams)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final int MAX_WEIGHT_G = 100_000;
    private static final int MAX_SIDE_MM = 2000;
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

        Boolean fragileValue = ai.path("fragile").isBoolean() ? ai.path("fragile").asBoolean() : null;
        List<ProductDraftResponse.Variant> variants = variants(ai.path("variants"), apparel,
                Boolean.TRUE.equals(fragileValue));
        if (variants.isEmpty()) {
            warnings.add(apparel ? "Add at least one size." : "Add at least one pack size.");
        } else if (variants.stream().anyMatch(v -> v.shippingWeightG() != null)) {
            warnings.add("Weights and box sizes are estimates; weigh and measure one packed parcel before publishing.");
        } else {
            warnings.add("Fill in the net and shipping weight for each variant.");
        }

        List<ProductDraftResponse.ComplianceNote> compliance = ProductComplianceCheck.check(ai.path("labelFacts"),
                apparel, ingredients, allergens, apparelDto == null ? null : apparelDto.fabricComposition(),
                apparelDto == null ? null : apparelDto.careInstructions());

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
        String description = text(ai, "description", 20000);
        String originPlace = text(ai, "originPlace", 120);
        String brand = text(ai, "brand", 120);

        Map<String, Object> filled = new LinkedHashMap<>();
        filled.put("name", name);
        filled.put("categoryId", categoryId);
        filled.put("description", description);
        filled.put("originPlace", originPlace);
        filled.put("brand", brand);
        filled.put("veg", veg);
        filled.put("ingredients", ingredients);
        filled.put("nutrition", nutrition);
        filled.put("allergens", allergens);
        filled.put("shelfLifeDays", shelfLifeDays);
        filled.put("storageInstructions", storageInstructions);
        filled.put("hsCode", hsCode);
        filled.put("fragile", fragileValue);
        if (apparelDto != null) {
            filled.put("gender", apparelDto.gender());
            filled.put("fabric", apparelDto.fabric());
            filled.put("fabricComposition", apparelDto.fabricComposition());
            filled.put("careInstructions", apparelDto.careInstructions());
            filled.put("stitchType", apparelDto.stitchType());
        }
        filled.put("variants", variants);
        Map<String, DraftFieldSource> sources = sources(ai.path("sources"), filled);
        if (nutrition != null) {
            sources.put("nutrition", DraftFieldSource.LABEL);
        }
        if (hsCode != null) {
            sources.put("hsCode", DraftFieldSource.ESTIMATE);
        }
        if (compliance.stream().anyMatch(n -> "ALLERGEN_ADDED".equals(n.code()))) {
            sources.putIfAbsent("allergens", DraftFieldSource.ESTIMATE);
        }
        if (variants.stream().anyMatch(v -> v.shippingWeightG() != null || v.lengthMm() != null)) {
            sources.put("weights", DraftFieldSource.ESTIMATE);
        }

        return new ProductDraftResponse(type, name, categoryId, text(ai, "shortDescription", 500),
                description, originPlace, brand, veg,
                text(ai, "seoTitle", 160), text(ai, "seoDescription", 320), ingredients, nutrition, shelfLifeDays,
                storageInstructions, hsCode, fragileValue, tags(ai.path("tags")),
                allergens, apparelDto, variants, images, List.copyOf(warnings), compliance, sources, generatedBy);
    }

    /**
     * Keeps a source only for fields that ended up filled; an unknown or missing source counts as ESTIMATE.
     */
    private static Map<String, DraftFieldSource> sources(JsonNode node, Map<String, Object> filled) {
        Map<String, DraftFieldSource> sources = new LinkedHashMap<>();
        filled.forEach((field, value) -> {
            boolean empty = value == null || (value instanceof Collection<?> c && c.isEmpty());
            if (!empty) {
                DraftFieldSource source = enumValue(DraftFieldSource.class, node.path(field).asText(""));
                sources.put(field, source == null ? DraftFieldSource.ESTIMATE : source);
            }
        });
        return sources;
    }

    static DraftRewriteResponse sanitizeRewrite(JsonNode ai, DraftRewriteField field, String generatedBy) {
        if (field == DraftRewriteField.TAGS) {
            return new DraftRewriteResponse(field, List.of(), tags(ai.path("tags")), generatedBy);
        }
        List<String> options = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (JsonNode node : ai.path("options")) {
            String value = clean(node.isTextual() ? node.asText() : null, field.maxLength());
            if (value != null && field != DraftRewriteField.DESCRIPTION) {
                value = value.replaceAll("\\s+", " ");
            }
            if (value != null && options.size() < 3 && seen.add(value.toLowerCase(Locale.ROOT))) {
                options.add(value);
            }
        }
        return new DraftRewriteResponse(field, List.copyOf(options), Set.of(), generatedBy);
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

    private static List<ProductDraftResponse.Variant> variants(JsonNode nodes, boolean apparel, boolean fragile) {
        List<ProductDraftResponse.Variant> variants = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (JsonNode node : nodes) {
            if (variants.size() == MAX_VARIANTS) {
                break;
            }
            String name = text(node, "name", 80);
            if (!apparel) {
                if (name != null && seen.add(name.toLowerCase(Locale.ROOT))) {
                    Integer net = integer(node.path("netWeightG"), 1, MAX_WEIGHT_G);
                    variants.add(withWeights(new ProductDraftResponse.Variant(name, null, null, null,
                            net != null ? net : packWeight(name), null, null, null, null), node, false, fragile));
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
                variants.add(withWeights(new ProductDraftResponse.Variant(name, size, colour,
                        colour == null ? null : hex, integer(node.path("netWeightG"), 1, MAX_WEIGHT_G), null, null,
                        null, null), node, true, fragile));
            }
        }
        if (apparel) {
            variants.sort((a, b) -> SizeOrder.COMPARATOR.compare(a.size(), b.size()));
        }
        return variants;
    }

    /**
     * Adds the AI's packed weight and box size, or a rough packed weight from the net weight when the AI
     * gave none. A packed weight below the net weight is impossible and is replaced by the rough estimate.
     */
    private static ProductDraftResponse.Variant withWeights(ProductDraftResponse.Variant v, JsonNode node,
                                                            boolean apparel, boolean fragile) {
        Integer net = v.netWeightG();
        Integer shipping = integer(node.path("shippingWeightG"), 1, MAX_WEIGHT_G);
        if (shipping != null && net != null && shipping < net) {
            shipping = null;
        }
        if (shipping == null && net != null) {
            int packing = apparel ? 80 : Math.max(60, net / 10) + (fragile ? 150 : 40);
            shipping = Math.min(MAX_WEIGHT_G, roundUp(net + packing, 10));
        }
        return new ProductDraftResponse.Variant(v.name(), v.size(), v.colour(), v.colourHex(), net, shipping,
                integer(node.path("lengthMm"), 1, MAX_SIDE_MM), integer(node.path("widthMm"), 1, MAX_SIDE_MM),
                integer(node.path("heightMm"), 1, MAX_SIDE_MM));
    }

    /** "500 g", "1 kg", "1.5kg" to grams; null for names like "Pack of 2". */
    static Integer packWeight(String name) {
        Matcher matcher = PACK_WEIGHT.matcher(name);
        if (!matcher.find()) {
            return null;
        }
        double amount = Double.parseDouble(matcher.group(1));
        double grams = matcher.group(2).toLowerCase(Locale.ROOT).startsWith("k") ? amount * 1000 : amount;
        long rounded = Math.round(grams);
        return rounded < 1 || rounded > MAX_WEIGHT_G ? null : (int) rounded;
    }

    private static int roundUp(int value, int step) {
        return ((value + step - 1) / step) * step;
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
