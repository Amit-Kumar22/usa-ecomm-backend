package com.biharibazaar.api.cms.domain;

import java.util.Arrays;
import java.util.Optional;

/**
 * The pages the storefront links to. Adding one needs a migration (CHECK constraint).
 */
public enum PageSlug {
    ABOUT("about", "About us"),
    SHIPPING_POLICY("shipping-policy", "Shipping policy"),
    REFUND_POLICY("refund-policy", "Refund policy"),
    PRIVACY_POLICY("privacy-policy", "Privacy policy"),
    TERMS("terms", "Terms of service"),
    FAQ("faq", "Frequently asked questions"),
    SIZE_GUIDE("size-guide", "Size guide"),
    RETURNS_AND_EXCHANGES("returns-and-exchanges", "Returns and exchanges"),
    CONTACT("contact", "Contact us");

    private final String slug;
    private final String defaultTitle;

    PageSlug(String slug, String defaultTitle) {
        this.slug = slug;
        this.defaultTitle = defaultTitle;
    }

    public String slug() {
        return slug;
    }

    public String defaultTitle() {
        return defaultTitle;
    }

    public static Optional<PageSlug> fromSlug(String value) {
        return Arrays.stream(values()).filter(page -> page.slug.equals(value)).findFirst();
    }
}
