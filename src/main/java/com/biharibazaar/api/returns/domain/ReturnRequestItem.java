package com.biharibazaar.api.returns.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;

@Getter
@Entity
@Table(name = "return_request_items")
public class ReturnRequestItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "return_id", nullable = false, updatable = false)
    private ReturnRequest returnRequest;

    @Column(name = "order_item_id", nullable = false, updatable = false)
    private Long orderItemId;

    @Column(name = "quantity", nullable = false, updatable = false)
    private int quantity;

    protected ReturnRequestItem() {
    }

    ReturnRequestItem(ReturnRequest returnRequest, Long orderItemId, int quantity) {
        this.returnRequest = returnRequest;
        this.orderItemId = orderItemId;
        this.quantity = quantity;
    }
}
