package com.biharibazaar.api.issue.domain;

import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.order.domain.CustomerOrder;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;

import java.util.Objects;

/**
 * A private photo. It is uploaded first and then used in one report.
 */
@Getter
@Entity
@Table(name = "order_issue_photos")
public class OrderIssuePhoto extends BaseEntity {

    @Column(name = "order_id", nullable = false, updatable = false)
    private Long orderId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(name = "issue_id")
    private Long issueId;

    @Column(name = "file_key", nullable = false, length = 255, updatable = false)
    private String fileKey;

    @Column(name = "content_type", nullable = false, length = 32, updatable = false)
    private String contentType;

    @Column(name = "size_bytes", nullable = false, updatable = false)
    private int sizeBytes;

    protected OrderIssuePhoto() {
        // Required by JPA.
    }

    public OrderIssuePhoto(CustomerOrder order, String fileKey, String contentType, int sizeBytes) {
        this.orderId = Objects.requireNonNull(order.getId());
        this.userId = order.getUserId();
        this.fileKey = Objects.requireNonNull(fileKey);
        this.contentType = Objects.requireNonNull(contentType);
        this.sizeBytes = sizeBytes;
    }

    public void useIn(OrderIssue issue) {
        this.issueId = Objects.requireNonNull(issue.getId());
    }
}
