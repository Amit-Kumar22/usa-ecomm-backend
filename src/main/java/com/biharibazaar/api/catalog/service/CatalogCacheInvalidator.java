package com.biharibazaar.api.catalog.service;

import com.biharibazaar.api.common.tx.AfterCommit;
import com.biharibazaar.api.config.CacheConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Clears all catalog caches once the admin change has committed, so a concurrent reader cannot
 * re-populate a cache with data from before the commit.
 */
@Component
@RequiredArgsConstructor
public class CatalogCacheInvalidator {

    private static final List<String> CATALOG_CACHES = List.of(
            CacheConfig.CATEGORY_TREE, CacheConfig.PRODUCT_DETAIL, CacheConfig.RELATED_PRODUCTS, CacheConfig.HOME_FEED);

    private final CacheManager cacheManager;

    public void invalidateAfterCommit() {
        AfterCommit.run(this::invalidateNow);
    }

    public void invalidateNow() {
        for (String name : CATALOG_CACHES) {
            Cache cache = cacheManager.getCache(name);
            if (cache != null) {
                cache.clear();
            }
        }
    }
}
