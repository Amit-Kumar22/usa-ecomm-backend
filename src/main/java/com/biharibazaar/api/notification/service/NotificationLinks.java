package com.biharibazaar.api.notification.service;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.notification.config.NotificationProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Builds the links in messages from configuration, so no address is fixed in code.
 */
@Component
@RequiredArgsConstructor
public class NotificationLinks {

    public static final String ONE_CLICK_UNSUBSCRIBE_PATH = ApiPaths.PUBLIC + "/notifications/unsubscribe/one-click";

    private final NotificationProperties properties;

    /**
     * Storefront path (without the host), used for in-app notifications.
     */
    public String orderPath(String orderId) {
        return properties.links().orderPath() + orderId;
    }

    public String productPath(String slug) {
        return properties.links().productPath() + slug;
    }

    public String cartPath() {
        return properties.links().cartPath();
    }

    public String order(String orderId) {
        return storefront(orderPath(orderId));
    }

    public String product(String slug) {
        return storefront(productPath(slug));
    }

    public String review(String slug) {
        return storefront(productPath(slug)) + "#reviews";
    }

    public String cart() {
        return storefront(cartPath());
    }

    public String preferences() {
        return storefront(properties.links().preferencesPath());
    }

    public String unsubscribe(String token) {
        return UriComponentsBuilder.fromUriString(properties.storefrontUrl())
                .path(properties.links().unsubscribePath())
                .queryParam("token", token)
                .build().toUriString();
    }

    /**
     * RFC 8058 one-click address for the {@code List-Unsubscribe} header, or null without API_PUBLIC_URL.
     */
    public String oneClickUnsubscribe(String token) {
        if (!properties.hasApiPublicUrl()) {
            return null;
        }
        return UriComponentsBuilder.fromUriString(properties.apiPublicUrl())
                .path(ONE_CLICK_UNSUBSCRIBE_PATH)
                .queryParam("token", token)
                .build().toUriString();
    }

    public String withToken(String baseUrl, String path, String token) {
        return UriComponentsBuilder.fromUriString(baseUrl).path(path).queryParam("token", token).build().toUriString();
    }

    private String storefront(String path) {
        return UriComponentsBuilder.fromUriString(properties.storefrontUrl()).path(path).build().toUriString();
    }
}
