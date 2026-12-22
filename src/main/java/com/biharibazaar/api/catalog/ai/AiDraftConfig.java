package com.biharibazaar.api.catalog.ai;

import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.ClientHttpRequestFactorySettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import java.util.EnumMap;
import java.util.Map;

/**
 * Sets up the AI services for product drafts. Off by default; a provider without its key stays off, so the
 * rest of the app never depends on it. With several keys set the admin picks per request and
 * {@code AI_PROVIDER} is the default.
 */
@Slf4j
@Configuration(proxyBeanMethods = false)
public class AiDraftConfig {

    @Bean
    public ProductDraftAiRegistry productDraftAiRegistry(AiDraftProperties properties, ObjectMapper objectMapper) {
        if (properties.provider() == AiDraftProperties.Provider.NONE) {
            log.info("AI product drafts are off (AI_PROVIDER is not set)");
            return ProductDraftAiRegistry.none();
        }
        Map<AiProvider, ProductDraftAi> services = new EnumMap<>(AiProvider.class);
        AiDraftProperties.Gemini gemini = properties.gemini();
        if (gemini.isConfigured()) {
            RestClient http = RestClient.builder()
                    .baseUrl(gemini.apiUrl())
                    .requestFactory(ClientHttpRequestFactoryBuilder.jdk().build(ClientHttpRequestFactorySettings.defaults()
                            .withConnectTimeout(gemini.connectTimeout())
                            .withReadTimeout(gemini.readTimeout())))
                    .build();
            services.put(AiProvider.GEMINI, new GeminiProductDraftAi(http, gemini, objectMapper));
        }
        AiDraftProperties.Claude claude = properties.claude();
        if (claude.isConfigured()) {
            services.put(AiProvider.CLAUDE, new ClaudeProductDraftAi(AnthropicOkHttpClient.builder()
                    .apiKey(claude.apiKey())
                    .baseUrl(claude.apiUrl())
                    .timeout(claude.timeout())
                    .maxRetries(1)
                    .build(), claude, objectMapper));
        }
        AiProvider preferred = AiProvider.valueOf(properties.provider().name());
        ProductDraftAiRegistry registry = new ProductDraftAiRegistry(services, preferred);
        if (!registry.isEnabled()) {
            log.warn("AI product drafts are off: AI_PROVIDER={} but neither GEMINI_API_KEY nor CLAUDE_API_KEY is set",
                    properties.provider());
        } else {
            registry.providers().forEach(provider -> log.info("AI product drafts can use {}{}",
                    services.get(provider).label(), registry.defaultProvider().orElse(null) == provider ? " (default)" : ""));
        }
        return registry;
    }
}
