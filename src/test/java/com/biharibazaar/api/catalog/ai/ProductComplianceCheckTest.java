package com.biharibazaar.api.catalog.ai;

import com.biharibazaar.api.catalog.domain.Allergen;
import com.biharibazaar.api.catalog.dto.ProductDraftResponse.ComplianceNote;
import com.biharibazaar.api.catalog.dto.ProductDraftResponse.Severity;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ProductComplianceCheckTest {

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void foodLabelProblemsAreReportedMostSeriousFirst() throws Exception {
        Set<Allergen> allergens = EnumSet.of(Allergen.WHEAT);
        List<ComplianceNote> notes = ProductComplianceCheck.check(json.readTree("""
                {"labelVisible":true,"englishLabel":false,"originStatement":false,"netQuantityText":"500 g",
                 "allergenStatement":false,"importConcerns":["dairy","BETEL_NUT","unknown"]}"""), false,
                "Wheat flour, jaggery, desi ghee, cashew pieces, coconut milk", allergens, null, null);

        assertThat(notes).extracting(ComplianceNote::code).contains("LABEL_NOT_ENGLISH", "ORIGIN_MISSING",
                "NET_QUANTITY_METRIC_ONLY", "ALLERGEN_ADDED", "ALLERGEN_STATEMENT_MISSING", "IMPORT_DAIRY",
                "IMPORT_BETEL_NUT", "FDA_PRIOR_NOTICE");
        assertThat(notes.get(0).severity()).isEqualTo(Severity.HIGH);
        assertThat(notes.get(notes.size() - 1).severity()).isEqualTo(Severity.LOW);
        assertThat(allergens).containsExactlyInAnyOrder(Allergen.WHEAT, Allergen.MILK, Allergen.TREE_NUTS);
    }

    @Test
    void aGoodLabelOnlyGetsTheGeneralNote() throws Exception {
        List<ComplianceNote> notes = ProductComplianceCheck.check(json.readTree("""
                {"labelVisible":true,"englishLabel":true,"originStatement":true,
                 "netQuantityText":"500 g (17.6 oz)","allergenStatement":true,"importConcerns":[]}"""), false,
                "Wheat flour, jaggery", EnumSet.of(Allergen.WHEAT), null, null);
        assertThat(notes).extracting(ComplianceNote::code).containsExactly("FDA_PRIOR_NOTICE");
    }

    @Test
    void ingredientWordsMapToAllergensWithoutFalseAlarms() {
        assertThat(ProductComplianceCheck.allergensIn("Coconut milk, peanut butter, til, maida"))
                .containsExactlyInAnyOrder(Allergen.PEANUTS, Allergen.SESAME, Allergen.WHEAT);
        assertThat(ProductComplianceCheck.allergensIn("Gluten free, egg free besan, sugar")).isEmpty();
        assertThat(ProductComplianceCheck.allergensIn("Sugar free, milk solids")).containsExactly(Allergen.MILK);
        assertThat(ProductComplianceCheck.allergensIn("Made without eggs")).isEmpty();
        assertThat(ProductComplianceCheck.allergensIn(null)).isEmpty();
    }

    @Test
    void clothingNeedsFiberCareAndOrigin() throws Exception {
        JsonNode tag = json.readTree("{\"labelVisible\":true,\"originStatement\":false,\"importConcerns\":[\"SILK_OR_WOOL\"]}");
        List<ComplianceNote> notes = ProductComplianceCheck.check(tag, true, null, EnumSet.noneOf(Allergen.class),
                null, null);
        assertThat(notes).extracting(ComplianceNote::code).contains("FIBER_CONTENT_MISSING", "CARE_LABEL_MISSING",
                "ORIGIN_MISSING", "IMPORT_SILK_WOOL", "TEXTILE_LABEL_RULES").doesNotContain("FDA_PRIOR_NOTICE");

        List<ComplianceNote> complete = ProductComplianceCheck.check(json.readTree("{\"labelVisible\":true,"
                + "\"originStatement\":true,\"importConcerns\":[]}"), true, null, EnumSet.noneOf(Allergen.class),
                "100% cotton", "Machine wash cold");
        assertThat(complete).extracting(ComplianceNote::code).containsExactly("TEXTILE_LABEL_RULES");
    }
}
