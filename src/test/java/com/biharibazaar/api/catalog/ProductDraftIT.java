package com.biharibazaar.api.catalog;

import com.biharibazaar.api.catalog.ai.AiDraftException;
import com.biharibazaar.api.catalog.ai.AiProvider;
import com.biharibazaar.api.catalog.ai.ProductDraftAi;
import com.biharibazaar.api.catalog.ai.ProductDraftAiRegistry;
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
import java.util.Optional;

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
    private ProductDraftAiRegistry registry;

    private final ProductDraftAi ai = org.mockito.Mockito.mock(ProductDraftAi.class);
    private final ProductDraftAi claude = org.mockito.Mockito.mock(ProductDraftAi.class);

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
        when(claude.isEnabled()).thenReturn(true);
        when(claude.label()).thenReturn("claude / test");
        when(registry.isEnabled()).thenReturn(true);
        when(registry.defaultProvider()).thenReturn(Optional.of(AiProvider.GEMINI));
        when(registry.providers()).thenReturn(List.of(AiProvider.GEMINI, AiProvider.CLAUDE));
        when(registry.resolve(null)).thenReturn(Optional.of(ai));
        when(registry.resolve(AiProvider.GEMINI)).thenReturn(Optional.of(ai));
        when(registry.resolve(AiProvider.CLAUDE)).thenReturn(Optional.of(claude));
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

        JsonNode status = api.get(DRAFT, admin).json();
        assertThat(status.path("enabled").asBoolean()).isTrue();
        assertThat(status.path("defaultProvider").asText()).isEqualTo("GEMINI");
        assertThat(status.path("providers").findValuesAsText("id")).containsExactly("GEMINI", "CLAUDE");
        assertThat(status.path("providers").path(1).path("model").asText()).isEqualTo("claude / test");
    }

    @Test
    void theAdminCanPickTheAi() throws Exception {
        String photo = catalog.uploadImage();
        when(claude.generate(anyString(), anyString(), anyList(), anyMap())).thenReturn(json.readTree(
                "{\"productType\":\"FOOD\",\"name\":\"Thekua\",\"variants\":[{\"name\":\"250 g\"}]}"));
        Response picked = api.post(DRAFT, Map.of("mediaAssetIds", List.of(photo), "provider", "CLAUDE",
                "productType", "FOOD"), admin);
        assertThat(picked.status()).as(picked.raw()).isEqualTo(200);
        assertThat(picked.json().path("generatedBy").asText()).isEqualTo("claude / test");
        verify(ai, org.mockito.Mockito.never()).generate(anyString(), anyString(), any(), anyMap());

        when(registry.resolve(AiProvider.CLAUDE)).thenReturn(Optional.empty());
        Response notSetUp = api.post(DRAFT, Map.of("mediaAssetIds", List.of(photo), "provider", "CLAUDE"), admin);
        assertThat(notSetUp.status()).as(notSetUp.raw()).isEqualTo(400);
        assertThat(notSetUp.raw()).contains("AiProvider");
        assertThat(api.post(DRAFT, Map.of("mediaAssetIds", List.of(photo), "provider", "OPENAI"), admin).status())
                .isEqualTo(400);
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

        when(registry.isEnabled()).thenReturn(false);
        assertThat(api.post(DRAFT, Map.of("mediaAssetIds", List.of(photo)), admin).status()).isEqualTo(503);
        assertThat(api.get(DRAFT, admin).json().path("enabled").asBoolean()).isFalse();
        verify(ai, org.mockito.Mockito.times(1)).generate(anyString(), anyString(), any(), anyMap());
    }
}
