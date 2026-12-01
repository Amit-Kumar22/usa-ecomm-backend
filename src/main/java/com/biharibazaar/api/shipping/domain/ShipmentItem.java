package com.biharibazaar.api.shipping.domain;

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
@Table(name = "shipment_items")
public class ShipmentItem extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shipment_id", nullable = false, updatable = false)
    private Shipment shipment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_item_id", nullable = false, updatable = false)
    private OrderItem orderItem;

    @Column(name = "quantity", nullable = false, updatable = false)
    private int quantity;

    protected ShipmentItem() {
        // Required by JPA.
    }

    ShipmentItem(Shipment shipment, OrderItem orderItem, int quantity) {
        this.shipment = Objects.requireNonNull(shipment);
        this.orderItem = Objects.requireNonNull(orderItem);
        this.quantity = quantity;
    }
}
