package com.biharibazaar.api.inventory.domain;

public enum QcStatus {
    /** Received, awaiting quality check; not sellable. */
    PENDING,
    PASSED,
    /** Rejected at QC; the quantity is written off as damaged. */
    FAILED
}
