package com.biharibazaar.api.catalog.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.common.money.Money;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Objects;

/**
 * A purchasable SKU. {@code price} and {@code compareAtPrice} are in USD; {@code costPrice} is the
 * INR purchase cost from the Bihar supplier and must never be exposed on public APIs.
 */
@Getter
@AuditTrail
@Entity
@Table(name = "product_variants")
public class ProductVariant extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false, updatable = false)
    private Product product;

    @Column(name = "sku", nullable = false, length = 40)
    private String sku;

    @Column(name = "name", nullable = false, length = 80)
    private String name;

    @Column(name = "net_weight_g", nullable = false)
    private int netWeightG;

    @Column(name = "shipping_weight_g", nullable = false)
    private int shippingWeightG;

    @Column(name = "length_mm")
    private Integer lengthMm;

    @Column(name = "width_mm")
    private Integer widthMm;

    @Column(name = "height_mm")
    private Integer heightMm;

    @Embedded
    @AttributeOverride(name = "amountMinor", column = @Column(name = "price_amount_minor", nullable = false))
    @AttributeOverride(name = "currency", column = @Column(name = "price_currency", nullable = false, length = 3))
    private Money price;

    @Embedded
    @AttributeOverride(name = "amountMinor", column = @Column(name = "compare_at_amount_minor"))
    @AttributeOverride(name = "currency", column = @Column(name = "compare_at_currency", length = 3))
    private Money compareAtPrice;

    @Embedded
    @AttributeOverride(name = "amountMinor", column = @Column(name = "cost_amount_minor"))
    @AttributeOverride(name = "currency", column = @Column(name = "cost_currency", length = 3))
    private Money costPrice;

    @Column(name = "barcode", length = 32)
    private String barcode;

    /** Clothing size, e.g. M, 32 or Free Size. Empty for food. */
    @Column(name = "size_label", length = 20)
    private String size;

    @Column(name = "colour", length = 40)
    private String colour;

    /** Swatch colour as #RRGGBB. */
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "colour_hex", length = 7)
    private String colourHex;

    @Column(name = "max_qty_per_order", nullable = false)
    private int maxQtyPerOrder;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected ProductVariant() {
        // Required by JPA.
    }

    ProductVariant(Product product, String sku) {
        this.product = Objects.requireNonNull(product);
        this.sku = Objects.requireNonNull(sku);
        this.active = true;
    }

    public void update(VariantDetails details) {
        this.sku = details.sku();
        this.name = details.name();
        this.netWeightG = details.netWeightG();
        this.shippingWeightG = details.shippingWeightG();
        this.lengthMm = details.lengthMm();
        this.widthMm = details.widthMm();
        this.heightMm = details.heightMm();
        this.price = details.price();
        this.compareAtPrice = details.compareAtPrice();
        this.costPrice = details.costPrice();
        this.barcode = details.barcode();
        this.size = details.size();
        this.colour = details.colour();
        this.colourHex = details.colourHex();
        this.maxQtyPerOrder = details.maxQtyPerOrder();
        this.sortOrder = details.sortOrder();
        this.active = details.active();
    }

    public boolean isLive() {
        return active && deletedAt == null;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public void softDelete(Instant now) {
        this.deletedAt = now;
        this.active = false;
    }

    /**
     * Validated variant fields.
     */
    public record VariantDetails(String sku, String name, int netWeightG, int shippingWeightG, Integer lengthMm,
                                 Integer widthMm, Integer heightMm, Money price, Money compareAtPrice, Money costPrice,
                                 String barcode, int maxQtyPerOrder, int sortOrder, boolean active, String size,
                                 String colour, String colourHex) {
    }
}
