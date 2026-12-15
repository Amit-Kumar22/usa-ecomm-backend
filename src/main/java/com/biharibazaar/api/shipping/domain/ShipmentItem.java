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

    /*
     * Set only when a different size of the ordered product is sent in exchange; the order item then
     * stays the line it replaces (for value and customs), and these describe what is in the box.
     */
    @Column(name = "variant_id", updatable = false)
    private Long exchangeVariantId;

    @Column(name = "sku", length = 40, updatable = false)
    private String exchangeSku;

    @Column(name = "variant_name", length = 80, updatable = false)
    private String exchangeVariantName;

    @Column(name = "net_weight_g", updatable = false)
    private Integer exchangeNetWeightG;

    protected ShipmentItem() {
        // Required by JPA.
    }

    ShipmentItem(Shipment shipment, OrderItem orderItem, int quantity, Exchange exchange) {
        this.shipment = Objects.requireNonNull(shipment);
        this.orderItem = Objects.requireNonNull(orderItem);
        this.quantity = quantity;
        if (exchange != null) {
            this.exchangeVariantId = exchange.variantId();
            this.exchangeSku = exchange.sku();
            this.exchangeVariantName = exchange.variantName();
            this.exchangeNetWeightG = exchange.netWeightG();
        }
    }

    public boolean isExchange() {
        return exchangeVariantId != null;
    }

    /** The variant actually packed. */
    public Long variantId() {
        return isExchange() ? exchangeVariantId : orderItem.getVariantId();
    }

    public String sku() {
        return isExchange() ? exchangeSku : orderItem.getSku();
    }

    public String variantName() {
        return isExchange() ? exchangeVariantName : orderItem.getVariantName();
    }

    public int netWeightG() {
        return isExchange() ? exchangeNetWeightG : orderItem.getNetWeightG();
    }

    /**
     * A different variant of the same product, sent in place of the ordered one.
     */
    public record Exchange(Long variantId, String sku, String variantName, int netWeightG) {

        public Exchange {
            Objects.requireNonNull(variantId);
            Objects.requireNonNull(sku);
            Objects.requireNonNull(variantName);
            if (netWeightG <= 0) {
                throw new IllegalArgumentException("netWeightG must be positive");
            }
        }
    }
}
