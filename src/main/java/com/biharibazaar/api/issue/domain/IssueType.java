package com.biharibazaar.api.issue.domain;

public enum IssueType {
    DAMAGED,
    WRONG_ITEM,
    MISSING_ITEM,
    /** Clothing that does not fit; the customer asks for another size of the same product. */
    SIZE_EXCHANGE;

    /** There is nothing to photograph when an item is missing or only the size is wrong. */
    public boolean needsPhotos() {
        return this == DAMAGED || this == WRONG_ITEM;
    }
}
