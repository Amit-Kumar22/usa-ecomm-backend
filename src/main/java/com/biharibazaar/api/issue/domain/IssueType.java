package com.biharibazaar.api.issue.domain;

public enum IssueType {
    DAMAGED,
    WRONG_ITEM,
    MISSING_ITEM;

    /** There is nothing to photograph when an item is missing. */
    public boolean needsPhotos() {
        return this != MISSING_ITEM;
    }
}
