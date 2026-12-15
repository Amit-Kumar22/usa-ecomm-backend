package com.biharibazaar.api.catalog.domain;

/**
 * How ready to wear a clothing product is.
 */
public enum StitchType {
    /** Ready to wear in the chosen size. */
    STITCHED,
    /** Mostly stitched, with room to fit (common for lehengas). */
    SEMI_STITCHED,
    /** Fabric only, to be tailored. */
    UNSTITCHED
}
