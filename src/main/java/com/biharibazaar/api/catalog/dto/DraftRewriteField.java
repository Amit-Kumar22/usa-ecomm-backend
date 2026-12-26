package com.biharibazaar.api.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Product form fields the AI can rewrite on their own, with the longest text each may hold.
 */
@Schema(name = "DraftRewriteField", description = "The product field to rewrite")
public enum DraftRewriteField {
    NAME(160, "a product name, under 100 characters"),
    SHORT_DESCRIPTION(500, "a short description of one or two sentences, under 300 characters"),
    DESCRIPTION(20000, "a product description of two to four short plain-text paragraphs"),
    SEO_TITLE(160, "an SEO page title, under 60 characters"),
    SEO_DESCRIPTION(320, "an SEO meta description, under 155 characters"),
    TAGS(40, "up to 10 short lowercase tags");

    private final int maxLength;
    private final String shape;

    DraftRewriteField(int maxLength, String shape) {
        this.maxLength = maxLength;
        this.shape = shape;
    }

    public int maxLength() {
        return maxLength;
    }

    /** What a good value looks like, for the AI instructions. */
    public String shape() {
        return shape;
    }
}
