package com.biharibazaar.api.issue.domain;

public enum IssueStatus {
    OPEN,
    REFUND_APPROVED,
    RESHIP_APPROVED,
    /** Another size is being sent (SIZE_EXCHANGE). */
    EXCHANGE_APPROVED,
    REJECTED
}
