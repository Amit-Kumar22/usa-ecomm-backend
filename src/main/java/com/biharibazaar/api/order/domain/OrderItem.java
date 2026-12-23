package com.biharibazaar.api.order.domain;

import com.biharibazaar.api.catalog.service.StorefrontVariant;
import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.pricing.service.PriceBreakdown;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * An order line, copied from the catalog when the order was placed. Includes the customs data.
 */
@Getter
@Entity
@Table(name = "order_items")
public class OrderItem extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false, updatable = false)
    private CustomerOrder order;

    @Column(name = "variant_id", nullable = false, updatable = false)
    private Long variantId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "variant_public_id", nullable = false, updatable = false, length = 36)
    private String variantPublicId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "product_public_id", nullable = false, updatable = false, length = 36)
    private String productPublicId;

    @Column(name = "sku", nullable = false, updatable = false, length = 40)
    private String sku;

    @Column(name = "product_name", nullable = false, updatable = false, length = 160)
    private String productName;

    @Column(name = "variant_name", nullable = false, updatable = false, length = 80)
    private String variantName;

    @Column(name = "hs_code", nullable = false, updatable = false, length = 10)
    private String hsCode;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "country_of_origin", nullable = false, updatable = false, length = 2)
    private String countryOfOrigin;

    @Column(name = "quantity", nullable = false, updatable = false)
    private int quantity;

    @Column(name = "regular_unit_price_minor", nullable = false, updatable = false)
    private long regularUnitPriceMinor;

    @Column(name = "unit_price_minor", nullable = false, updatable = false)
    private long unitPriceMinor;

    @Column(name = "combo_discount_minor", nullable = false, updatable = false)
    private long comboDiscountMinor;

    @Column(name = "coupon_discount_minor", nullable = false, updatable = false)
    private long couponDiscountMinor;

    @Column(name = "net_amount_minor", nullable = false, updatable = false)
    private long netAmountMinor;

    @Column(name = "duty_rate_percent", nullable = false, updatable = false, precision = 7, scale = 4)
    private BigDecimal dutyRatePercent;

    @Column(name = "import_duty_minor", nullable = false, updatable = false)
    private long importDutyMinor;

    @Column(name = "net_weight_g", nullable = false, updatable = false)
    private int netWeightG;

    @Column(name = "shipping_weight_g", nullable = false, updatable = false)
    private int shippingWeightG;

    @Column(name = "length_mm", updatable = false)
    private Integer lengthMm;

    @Column(name = "width_mm", updatable = false)
    private Integer widthMm;

    @Column(name = "height_mm", updatable = false)
    private Integer heightMm;

    /** Fibre content of clothing at the time of the order, for customs; {@code null} for food. */
    @Column(name = "material", length = 200, updatable = false)
    private String material;

    protected OrderItem() {
        // Required by JPA.
    }

    OrderItem(CustomerOrder order, StorefrontVariant variant, int quantity, PriceBreakdown.Line price) {
        this.order = Objects.requireNonNull(order);
        this.variantId = variant.id();
        this.variantPublicId = variant.publicId();
        this.productPublicId = variant.productPublicId();
        this.sku = variant.sku();
        this.productName = variant.productName();
        this.variantName = variant.variantName();
        this.hsCode = variant.hsCode();
        this.countryOfOrigin = variant.countryOfOrigin();
        this.quantity = quantity;
        this.regularUnitPriceMinor = variant.regularPrice().amountMinor();
        this.unitPriceMinor = variant.price().amountMinor();
        this.comboDiscountMinor = price.comboDiscount().amountMinor();
        this.couponDiscountMinor = price.couponDiscount().amountMinor();
        this.netAmountMinor = price.net().amountMinor();
        this.dutyRatePercent = price.dutyRatePercent();
        this.importDutyMinor = price.importDuty().amountMinor();
        this.netWeightG = variant.netWeightG();
        this.shippingWeightG = variant.shippingWeightG();
        this.lengthMm = variant.lengthMm();
        this.widthMm = variant.widthMm();
        this.heightMm = variant.heightMm();
        this.material = variant.material();
    }
}
