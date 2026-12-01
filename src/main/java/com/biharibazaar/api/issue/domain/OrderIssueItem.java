package com.biharibazaar.api.issue.domain;

import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.order.domain.OrderItem;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;

import java.util.Objects;

@Getter
@Entity
@Table(name = "order_issue_items")
public class OrderIssueItem extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "issue_id", nullable = false, updatable = false)
    private OrderIssue issue;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_item_id", nullable = false, updatable = false)
    private OrderItem orderItem;

    @Column(name = "quantity", nullable = false, updatable = false)
    private int quantity;

    protected OrderIssueItem() {
        // Required by JPA.
    }

    OrderIssueItem(OrderIssue issue, OrderItem orderItem, int quantity) {
        this.issue = Objects.requireNonNull(issue);
        this.orderItem = Objects.requireNonNull(orderItem);
        this.quantity = quantity;
    }
}
