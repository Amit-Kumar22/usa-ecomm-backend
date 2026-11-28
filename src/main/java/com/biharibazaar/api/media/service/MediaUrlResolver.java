package com.biharibazaar.api.media.service;

import com.biharibazaar.api.media.config.MediaProperties;
import com.biharibazaar.api.media.domain.MediaAsset;
import org.springframework.stereotype.Component;

/**
 * Builds public (CDN) URLs from storage keys. URLs are never stored, so moving to a different CDN
 * domain is a configuration change.
 */
@Component
public class MediaUrlResolver {

    private final String baseUrl;

    public MediaUrlResolver(MediaProperties properties) {
        String configured = properties.publicBaseUrl();
        this.baseUrl = configured.endsWith("/") ? configured.substring(0, configured.length() - 1) : configured;
    }

    public String url(String storageKey) {
        return storageKey == null ? null : baseUrl + "/" + storageKey;
    }

    public String url(MediaAsset asset) {
        return asset == null ? null : url(asset.getStorageKey());
    }
}
