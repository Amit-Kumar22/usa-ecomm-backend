package com.biharibazaar.api.catalog.ai;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The AI services set up on this server (those with a key) and the one used when the admin does not pick.
 */
public class ProductDraftAiRegistry {

    private final Map<AiProvider, ProductDraftAi> available;
    private final AiProvider defaultProvider;

    public ProductDraftAiRegistry(Map<AiProvider, ProductDraftAi> available, AiProvider preferred) {
        Map<AiProvider, ProductDraftAi> enabled = new EnumMap<>(AiProvider.class);
        available.forEach((provider, ai) -> {
            if (ai != null && ai.isEnabled()) {
                enabled.put(provider, ai);
            }
        });
        this.available = Collections.unmodifiableMap(enabled);
        this.defaultProvider = preferred != null && enabled.containsKey(preferred) ? preferred
                : enabled.keySet().stream().findFirst().orElse(null);
    }

    public static ProductDraftAiRegistry none() {
        return new ProductDraftAiRegistry(Map.of(), null);
    }

    public boolean isEnabled() {
        return !available.isEmpty();
    }

    /**
     * @return the default provider, or empty when no AI service is set up
     */
    public Optional<AiProvider> defaultProvider() {
        return Optional.ofNullable(defaultProvider);
    }

    /**
     * Providers set up on this server, default first.
     */
    public List<AiProvider> providers() {
        List<AiProvider> providers = new ArrayList<>(available.keySet());
        if (defaultProvider != null) {
            providers.remove(defaultProvider);
            providers.addFirst(defaultProvider);
        }
        return providers;
    }

    /**
     * @param requested the admin's choice, or null for the default
     * @return the service, or empty when that provider is not set up
     */
    public Optional<ProductDraftAi> resolve(AiProvider requested) {
        AiProvider provider = requested != null ? requested : defaultProvider;
        return provider == null ? Optional.empty() : Optional.ofNullable(available.get(provider));
    }
}
