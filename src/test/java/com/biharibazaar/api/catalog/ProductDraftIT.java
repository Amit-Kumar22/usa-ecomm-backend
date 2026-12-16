package com.biharibazaar.api.catalog;

import com.biharibazaar.api.catalog.ai.AiDraftException;
import com.biharibazaar.api.catalog.ai.ProductDraftAi;
import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.ApiClient.Response;
import com.biharibazaar.api.support.CatalogFixtures;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AI product drafts with the AI service replaced by a mock: photos are read from media storage, the
 * category list is offered, and the answer is cleaned before it reaches the form. Nothing is saved.
 */
class ProductDraftIT extends AbstractIntegrationTest {

    private static final String DRAFT = "/api/v1/admin/catalog/products/ai-draft";

    @MockitoBean
    private ProductDraftAi ai;

    @Autowired
    private JdbcTemplate jdbc;

    private final ObjectMapper json = new ObjectMapper();
    private String admin;
    private CatalogFixtures catalog;

    @BeforeEach
    void setUp() {
        admin = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        catalog = new CatalogFixtures(api, restTemplate, jdbc, admin);
        when(ai.isEnabled()).thenReturn(true);
        when(ai.label()).thenReturn("mock / test");
    }

    @Test
    void photosAndNotesBecomeFormSuggestions() throws Exception {
        String categoryId = catalog.category(CatalogFixtures.unique("Kurta "), null).path("publicId").asText();
        String photo = catalog.uploadImage();
        Integer productsBefore = jdbc.queryForObject("select count(*) from products", Integer.class);
        when(ai.generate(anyString(), anyString(), anyList(), anyMap())).thenReturn(json.readTree("""
                {"productType":"APPAREL","name":"Cotton Kurta","categoryId":"CATEGORY","hsCode":"6211.42",
                 "apparel":{"gender":"MEN","fabric":"Cotton","fabricComposition":"100% cotton",
                   "careInstructions":"Machine wash cold"},
                 "variants":[{"size":"l","colour":"White","colourHex":"#ffffff"},{"size":"m","colour":"White"}],
                 "imageAltTexts":["White cotton kurta"]}""".replace("CATEGORY", categoryId)));

        Response response = api.post(DRAFT, Map.of("mediaAssetIds", List.of(photo), "notes", "white kurta, M and L"), admin);

        assertThat(response.status()).as(response.raw()).isEqualTo(200);
        JsonNode draft = response.json();
        assertThat(draft.path("productType").asText()).isEqualTo("APPAREL");
        assertThat(draft.path("categoryId").asText()).isEqualTo(categoryId);
        assertThat(draft.path("variants")).extracting(v -> v.path("size").asText()).containsExactly("M", "L");
        assertThat(draft.path("images").get(0).path("mediaAssetId").asText()).isEqualTo(photo);
        assertThat(draft.path("generatedBy").asText()).isEqualTo("mock / test");
        assertThat(jdbc.queryForObject("select count(*) from products", Integer.class)).as("nothing is saved")
                .isEqualTo(productsBefore);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ProductDraftAi.Image>> images = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(ai).generate(anyString(), text.capture(), images.capture(), anyMap());
        assertThat(images.getValue()).hasSize(1);
        assertThat(images.getValue().get(0).mimeType()).isEqualTo("image/png");
        assertThat(images.getValue().get(0).data()).startsWith((byte) 0x89, (byte) 'P', (byte) 'N', (byte) 'G');
        assertThat(text.getValue()).contains("white kurta, M and L").contains(categoryId + ": ");

        assertThat(api.get(DRAFT, admin).json().path("enabled").asBoolean()).isTrue();
    }

    @Test
    void failuresAndBadRequestsAreReportedClearly() {
        String photo = catalog.uploadImage();
        when(ai.generate(anyString(), anyString(), anyList(), anyMap()))
                .thenThrow(new AiDraftException(AiDraftException.Reason.BUSY, "quota"));
        Response busy = api.post(DRAFT, Map.of("mediaAssetIds", List.of(photo)), admin);
        assertThat(busy.status()).as(busy.raw()).isEqualTo(429);

        assertThat(api.post(DRAFT, Map.of("mediaAssetIds", List.of()), admin).status()).isEqualTo(400);
        assertThat(api.post(DRAFT, Map.of("mediaAssetIds", List.of("1", "2", "3", "4", "5", "6")), admin).status())
                .as("more photos than allowed").isEqualTo(400);
        assertThat(api.post(DRAFT, Map.of("mediaAssetIds", List.of("00000000-0000-0000-0000-000000000000")), admin)
                .status()).isEqualTo(404);
        assertThat(api.post(DRAFT, Map.of("mediaAssetIds", List.of(photo)), null).status()).isEqualTo(401);

        when(ai.isEnabled()).thenReturn(false);
        assertThat(api.post(DRAFT, Map.of("mediaAssetIds", List.of(photo)), admin).status()).isEqualTo(503);
        assertThat(api.get(DRAFT, admin).json().path("enabled").asBoolean()).isFalse();
        verify(ai, org.mockito.Mockito.times(1)).generate(anyString(), anyString(), any(), anyMap());
    }
}
