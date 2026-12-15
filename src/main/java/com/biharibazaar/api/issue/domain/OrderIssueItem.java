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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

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

    /* The size wanted instead, for SIZE_EXCHANGE; a snapshot so the report reads the same later. */
    @Column(name = "exchange_variant_id", updatable = false)
    private Long exchangeVariantId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "exchange_variant_public_id", length = 36, updatable = false)
    private String exchangeVariantPublicId;

    @Column(name = "exchange_sku", length = 40, updatable = false)
    private String exchangeSku;

    @Column(name = "exchange_variant_name", length = 80, updatable = false)
    private String exchangeVariantName;

    protected OrderIssueItem() {
        // Required by JPA.
    }

    OrderIssueItem(OrderIssue issue, OrderIssue.Line line) {
        this.issue = Objects.requireNonNull(issue);
        this.orderItem = Objects.requireNonNull(line.item());
        this.quantity = line.quantity();
        if (line.exchange() != null) {
            this.exchangeVariantId = line.exchange().id();
            this.exchangeVariantPublicId = line.exchange().publicId();
            this.exchangeSku = line.exchange().sku();
            this.exchangeVariantName = line.exchange().variantName();
        }
    }
}
