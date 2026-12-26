package com.biharibazaar.api.catalog.ai;

import com.biharibazaar.api.catalog.domain.Allergen;
import com.biharibazaar.api.catalog.domain.Gender;
import com.biharibazaar.api.catalog.domain.ProductType;
import com.biharibazaar.api.catalog.domain.StitchType;
import com.biharibazaar.api.catalog.dto.DraftFieldSource;
import com.biharibazaar.api.catalog.dto.DraftRewriteField;
import com.biharibazaar.api.catalog.dto.DraftRewriteResponse;
import com.biharibazaar.api.catalog.dto.ProductDraftResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ProductDraftSanitizerTest {

    private static final Set<String> CATEGORIES = Set.of("cat-sweets", "cat-lehenga");
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void foodKeepsLabelValuesAndDropsClothingFields() {
        ProductDraftResponse draft = sanitize("""
                {"productType":"FOOD","name":"  Gaya Thekua  ","categoryId":"cat-sweets","veg":true,
                 "ingredients":"Wheat flour, jaggery, ghee","nutritionFromLabel":true,
                 "nutrition":{"servingSize":"2 pieces (30 g)","servingsPerContainer":"About 8","caloriesKcal":140,
                   "totalFatMg":6000,"saturatedFatMg":3500,"transFatMg":0,"cholesterolMg":10,"sodiumMg":45,
                   "totalCarbohydrateMg":20000,"dietaryFiberMg":1000,"totalSugarsMg":9000,"addedSugarsMg":8000,
                   "proteinMg":2000},
                 "shelfLifeDays":60,"hsCode":"1905.90","allergens":["WHEAT","milk","NUTMEG"],
                 "apparel":{"fabricComposition":"100% cotton"},
                 "variants":[{"name":"500 g","size":"M","colour":"Red"},{"name":"500 G"},{"name":null}],
                 "tags":["Chhath Puja","sweets","bad#tag"],"imageAltTexts":["Thekua in a bowl"],
                 "checks":["Confirm the brand name"]}""", null, List.of("m1", "m2"));

        assertThat(draft.productType()).isEqualTo(ProductType.FOOD);
        assertThat(draft.name()).isEqualTo("Gaya Thekua");
        assertThat(draft.categoryId()).isEqualTo("cat-sweets");
        assertThat(draft.veg()).isTrue();
        assertThat(draft.nutrition().caloriesKcal()).isEqualTo(140);
        assertThat(draft.allergens()).containsExactlyInAnyOrder(Allergen.WHEAT, Allergen.MILK);
        assertThat(draft.apparel()).isNull();
        assertThat(draft.variants()).extracting(ProductDraftResponse.Variant::name).containsExactly("500 g");
        assertThat(draft.variants().get(0).size()).isNull();
        assertThat(draft.tags()).containsExactly("chhath-puja", "sweets");
        assertThat(draft.hsCode()).isEqualTo("1905.90");
        assertThat(draft.images()).extracting(ProductDraftResponse.Image::altText)
                .containsExactly("Thekua in a bowl", "Gaya Thekua");
        assertThat(draft.warnings()).contains("Confirm the brand name")
                .anyMatch(w -> w.contains("ingredients and allergens against the pack label"));
    }

    @Test
    void nutritionIsDroppedUnlessItWasReadFromALabel() {
        ProductDraftResponse draft = sanitize("""
                {"productType":"FOOD","nutritionFromLabel":false,"nutrition":{"caloriesKcal":140},"variants":[]}""",
                null, List.of());
        assertThat(draft.nutrition()).isNull();
        assertThat(draft.warnings()).anyMatch(w -> w.contains("Nutrition Facts")).anyMatch(w -> w.contains("pack size"));

        ProductDraftResponse partial = sanitize("""
                {"productType":"FOOD","nutritionFromLabel":true,"nutrition":{"caloriesKcal":-5,"proteinMg":2000}}""",
                null, List.of());
        assertThat(partial.nutrition().caloriesKcal()).as("negative values are dropped").isNull();
        assertThat(partial.nutrition().proteinMg()).isEqualTo(2000);
        assertThat(partial.warnings()).anyMatch(w -> w.contains("could not be read"));
    }

    @Test
    void clothingNormalisesSizesAndDropsFoodFields() {
        ProductDraftResponse draft = sanitize("""
                {"productType":"FOOD","name":"Banarasi Lehenga","categoryId":"cat-lehenga","veg":true,
                 "ingredients":"silk","allergens":["MILK"],"shelfLifeDays":30,"hsCode":"6204.42",
                 "apparel":{"gender":"women","fabric":"Silk","fabricComposition":"100% silk","stitchType":"semi stitched",
                   "careInstructions":"Dry clean only"},
                 "variants":[{"size":"xl","colour":"Maroon","colourHex":"#8b1a2b"},{"size":"s","colour":"Maroon","colourHex":"red"},
                   {"size":"2xl","colour":"Maroon"},{"size":"S","colour":"maroon"},{"size":"<script>","colour":"Red"},
                   {"size":"m","colour":null,"colourHex":"#FFFFFF"}]}""",
                ProductType.APPAREL, List.of());

        assertThat(draft.productType()).as("the admin's choice wins").isEqualTo(ProductType.APPAREL);
        assertThat(draft.veg()).isNull();
        assertThat(draft.ingredients()).isNull();
        assertThat(draft.allergens()).isEmpty();
        assertThat(draft.shelfLifeDays()).isNull();
        assertThat(draft.apparel().gender()).isEqualTo(Gender.WOMEN);
        assertThat(draft.apparel().stitchType()).isEqualTo(StitchType.SEMI_STITCHED);
        assertThat(draft.apparel().sizeChart()).isNull();
        assertThat(draft.variants()).extracting(ProductDraftResponse.Variant::size).containsExactly("S", "M", "XL", "XXL");
        assertThat(draft.variants()).extracting(ProductDraftResponse.Variant::colourHex)
                .containsExactly(null, null, "#8B1A2B", null);
        assertThat(draft.hsCode()).isEqualTo("6204.42");
    }

    @Test
    void unknownCategoriesAndMismatchedHsCodesAreNotTrusted() {
        ProductDraftResponse draft = sanitize("""
                {"productType":"APPAREL","categoryId":"cat-from-a-prompt-injection","hsCode":"1905.90",
                 "apparel":null,"variants":[]}""", null, List.of());
        assertThat(draft.categoryId()).isNull();
        assertThat(draft.hsCode()).as("food HS code on clothing").isNull();
        assertThat(draft.warnings()).anyMatch(w -> w.contains("category")).anyMatch(w -> w.contains("HS code"))
                .anyMatch(w -> w.contains("fabric composition")).anyMatch(w -> w.contains("at least one size"));

        assertThat(sanitize("{\"productType\":\"FOOD\",\"hsCode\":\"abc\"}", null, List.of()).hsCode()).isNull();
    }

    @Test
    void longTextIsCutToTheFormLimits() {
        String longName = "x".repeat(400);
        ProductDraftResponse draft = sanitize("{\"productType\":\"FOOD\",\"name\":\"" + longName
                + "\",\"seoTitle\":\"null\",\"checks\":[\"a\",\"b\",\"c\",\"d\",\"e\",\"f\",\"g\",\"h\",\"i\",\"j\"]}",
                null, List.of());
        assertThat(draft.name()).hasSize(160);
        assertThat(draft.seoTitle()).isNull();
        assertThat(draft.warnings()).contains("h").doesNotContain("i");
    }

    @Test
    void weightsComeFromTheAiOrThePackSizeAndAreMarkedAsEstimates() {
        ProductDraftResponse draft = sanitize("""
                {"productType":"FOOD","name":"Thekua","variants":[
                   {"name":"500 g","netWeightG":500,"shippingWeightG":640,"lengthMm":220,"widthMm":150,"heightMm":80},
                   {"name":"1 kg"},
                   {"name":"250 g","netWeightG":250,"shippingWeightG":100},
                   {"name":"Pack of 2"}],
                 "sources":{"name":"PHOTO","variants":"NOTES","ingredients":"LABEL","brand":"made-up"}}""",
                null, List.of());
        assertThat(draft.variants()).extracting(ProductDraftResponse.Variant::netWeightG)
                .containsExactly(500, 1000, 250, null);
        assertThat(draft.variants()).extracting(ProductDraftResponse.Variant::shippingWeightG)
                .as("AI value kept; estimated from the net weight; impossible value replaced; unknown stays empty")
                .containsExactly(640, 1140, 350, null);
        assertThat(draft.variants().get(0).lengthMm()).isEqualTo(220);
        assertThat(draft.warnings()).anyMatch(w -> w.contains("weigh and measure"));
        assertThat(draft.fieldSources()).containsEntry("name", DraftFieldSource.PHOTO)
                .containsEntry("variants", DraftFieldSource.NOTES)
                .containsEntry("weights", DraftFieldSource.ESTIMATE)
                .as("sources only for filled fields").doesNotContainKeys("ingredients", "brand");
        assertThat(ProductDraftSanitizer.packWeight("1.5kg")).isEqualTo(1500);
        assertThat(ProductDraftSanitizer.packWeight("Pack of 2")).isNull();
    }

    @Test
    void sourcesAreCorrectedWhereTheServerKnowsBetter() {
        ProductDraftResponse draft = sanitize("""
                {"productType":"FOOD","name":"Thekua","hsCode":"1905.90","nutritionFromLabel":true,
                 "nutrition":{"caloriesKcal":140},"ingredients":"wheat flour, jaggery",
                 "sources":{"hsCode":"LABEL","nutrition":"ESTIMATE"}}""", null, List.of());
        assertThat(draft.fieldSources()).containsEntry("hsCode", DraftFieldSource.ESTIMATE)
                .containsEntry("nutrition", DraftFieldSource.LABEL)
                .as("missing source counts as a guess").containsEntry("ingredients", DraftFieldSource.ESTIMATE)
                .containsEntry("name", DraftFieldSource.ESTIMATE);
        assertThat(draft.allergens()).as("wheat found in the ingredients").contains(Allergen.WHEAT);
        assertThat(draft.compliance()).extracting(ProductDraftResponse.ComplianceNote::code)
                .contains("ALLERGEN_ADDED", "NO_LABEL_PHOTO", "FDA_PRIOR_NOTICE");
    }

    @Test
    void rewriteKeepsUpToThreeCleanOptions() throws Exception {
        DraftRewriteResponse rewrite = ProductDraftSanitizer.sanitizeRewrite(json.readTree("""
                {"options":["  Gaya   Thekua  ","gaya thekua","Crunchy Thekua","Festive Thekua","Extra"],
                 "tags":["ignored"]}"""), DraftRewriteField.NAME, "test");
        assertThat(rewrite.options()).containsExactly("Gaya Thekua", "Crunchy Thekua", "Festive Thekua");
        assertThat(rewrite.tags()).isEmpty();

        DraftRewriteResponse tags = ProductDraftSanitizer.sanitizeRewrite(json.readTree(
                "{\"options\":[],\"tags\":[\"Chhath Puja\",\"bad#tag\"]}"), DraftRewriteField.TAGS, "test");
        assertThat(tags.options()).isEmpty();
        assertThat(tags.tags()).containsExactly("chhath-puja");
    }

    private ProductDraftResponse sanitize(String answer, ProductType type, List<String> mediaIds) {
        try {
            JsonNode node = json.readTree(answer);
            return ProductDraftSanitizer.sanitize(node, type, CATEGORIES, mediaIds, "test");
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
