package com.biharibazaar.api.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * In-process Caffeine caches with per-cache sizes and lifetimes. Catalog caches are also cleared
 * explicitly after every admin change, so the TTL only bounds staleness from other sources (banner
 * schedules, stock changes in the home feed).
 */
@Configuration(proxyBeanMethods = false)
@EnableCaching
public class CacheConfig {

    public static final String CATEGORY_TREE = "catalog.categoryTree";
    public static final String PRODUCT_DETAIL = "catalog.productDetail";
    public static final String RELATED_PRODUCTS = "catalog.relatedProducts";
    public static final String HOME_FEED = "catalog.homeFeed";
    public static final String BOUGHT_TOGETHER = "catalog.boughtTogether";

    @Bean
    public CacheManager cacheManager() {
        CaffeineCacheManager manager = new CaffeineCacheManager();
        manager.setCaffeine(Caffeine.newBuilder().maximumSize(10_000).expireAfterWrite(Duration.ofMinutes(10)));
        manager.registerCustomCache(CATEGORY_TREE,
                Caffeine.newBuilder().maximumSize(1).expireAfterWrite(Duration.ofHours(1)).build());
        manager.registerCustomCache(PRODUCT_DETAIL,
                Caffeine.newBuilder().maximumSize(5_000).expireAfterWrite(Duration.ofMinutes(30)).build());
        manager.registerCustomCache(RELATED_PRODUCTS,
                Caffeine.newBuilder().maximumSize(5_000).expireAfterWrite(Duration.ofMinutes(30)).build());
        manager.registerCustomCache(BOUGHT_TOGETHER,
                Caffeine.newBuilder().maximumSize(5_000).expireAfterWrite(Duration.ofHours(1)).build());
        manager.registerCustomCache(HOME_FEED,
                Caffeine.newBuilder().maximumSize(1).expireAfterWrite(Duration.ofMinutes(2)).build());
        return manager;
    }
}
