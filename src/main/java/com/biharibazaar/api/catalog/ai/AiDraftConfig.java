package com.biharibazaar.api.catalog.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.ClientHttpRequestFactorySettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/**
 * Chooses the AI service for product drafts. Off by default; a provider without its key also stays off,
 * so the rest of the app never depends on it.
 */
@Slf4j
@Configuration(proxyBeanMethods = false)
public class AiDraftConfig {

    @Bean
    public ProductDraftAi productDraftAi(AiDraftProperties properties, ObjectMapper objectMapper) {
        if (properties.provider() == AiDraftProperties.Provider.GEMINI) {
            AiDraftProperties.Gemini gemini = properties.gemini();
            if (!gemini.isConfigured()) {
                log.warn("AI product drafts are off: AI_PROVIDER=GEMINI but GEMINI_API_KEY is not set");
                return ProductDraftAi.disabled();
            }
            log.info("AI product drafts use Gemini model {}", gemini.model());
            RestClient http = RestClient.builder()
                    .baseUrl(gemini.apiUrl())
                    .requestFactory(ClientHttpRequestFactoryBuilder.jdk().build(ClientHttpRequestFactorySettings.defaults()
                            .withConnectTimeout(gemini.connectTimeout())
                            .withReadTimeout(gemini.readTimeout())))
                    .build();
            return new GeminiProductDraftAi(http, gemini, objectMapper);
        }
        log.info("AI product drafts are off (AI_PROVIDER is not set)");
        return ProductDraftAi.disabled();
    }
}
