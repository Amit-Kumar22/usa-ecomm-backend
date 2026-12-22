package com.biharibazaar.api.catalog.ai;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProductDraftAiRegistryTest {

    private static ProductDraftAi enabled() {
        ProductDraftAi ai = mock(ProductDraftAi.class);
        when(ai.isEnabled()).thenReturn(true);
        return ai;
    }

    @Test
    void picksThePreferredProviderAndListsItFirst() {
        ProductDraftAi gemini = enabled();
        ProductDraftAi claude = enabled();
        ProductDraftAiRegistry registry = new ProductDraftAiRegistry(
                Map.of(AiProvider.GEMINI, gemini, AiProvider.CLAUDE, claude), AiProvider.CLAUDE);

        assertThat(registry.isEnabled()).isTrue();
        assertThat(registry.defaultProvider()).contains(AiProvider.CLAUDE);
        assertThat(registry.providers()).containsExactly(AiProvider.CLAUDE, AiProvider.GEMINI);
        assertThat(registry.resolve(null)).containsSame(claude);
        assertThat(registry.resolve(AiProvider.GEMINI)).containsSame(gemini);
    }

    @Test
    void fallsBackToAnySetUpProviderWhenThePreferredOneHasNoKey() {
        ProductDraftAi gemini = enabled();
        ProductDraftAiRegistry registry = new ProductDraftAiRegistry(Map.of(AiProvider.GEMINI, gemini),
                AiProvider.CLAUDE);

        assertThat(registry.defaultProvider()).contains(AiProvider.GEMINI);
        assertThat(registry.resolve(AiProvider.CLAUDE)).isEmpty();
        assertThat(registry.resolve(null)).containsSame(gemini);
    }

    @Test
    void noneIsOff() {
        assertThat(ProductDraftAiRegistry.none().isEnabled()).isFalse();
        assertThat(ProductDraftAiRegistry.none().resolve(null)).isEmpty();
        assertThat(ProductDraftAiRegistry.none().providers()).isEmpty();
    }
}
