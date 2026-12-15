package com.biharibazaar.api.issue.event;

/**
 * An admin decided a reported problem.
 *
 * @param status     REFUND_APPROVED, RESHIP_APPROVED, EXCHANGE_APPROVED or REJECTED
 * @param resolution the answer shown to the customer
 */
public record IssueDecidedEvent(String issueId, String orderId, String orderNumber, String status, String resolution) {
}
