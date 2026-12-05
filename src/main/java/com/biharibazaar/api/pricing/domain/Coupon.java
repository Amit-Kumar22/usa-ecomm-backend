package com.biharibazaar.api.pricing.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.common.money.Currencies;
import com.biharibazaar.api.common.money.Money;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * A discount code on goods (never on shipping, duties or tax). With category or product restrictions
 * it discounts only the matching lines. The code stays reserved after deletion, because past orders
 * refer to it.
 */
@Getter
@AuditTrail
@Entity
@Table(name = "coupons")
public class Coupon extends BaseEntity {

    @Column(name = "code", nullable = false, length = 32, updatable = false)
    private String code;

    @Column(name = "description", length = 255)
    private String description;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "type", nullable = false, length = 16)
    private CouponType type;

    @Column(name = "percent_off", precision = 5, scale = 2)
    private BigDecimal percentOff;

    @Column(name = "amount_off_minor")
    private Long amountOffMinor;

    @Column(name = "min_order_value_minor", nullable = false)
    private long minOrderValueMinor;

    @Column(name = "max_discount_minor")
    private Long maxDiscountMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency", nullable = false, length = 3)
    private String currency = Currencies.SELLING;

    @Column(name = "valid_from")
    private Instant validFrom;

    @Column(name = "valid_to")
    private Instant validTo;

    @Column(name = "usage_limit_total")
    private Integer usageLimitTotal;

    @Column(name = "usage_limit_per_user")
    private Integer usageLimitPerUser;

    @Column(name = "first_order_only", nullable = false)
    private boolean firstOrderOnly;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @ElementCollection
    @CollectionTable(name = "coupon_categories", joinColumns = @JoinColumn(name = "coupon_id"))
    @Column(name = "category_id", nullable = false)
    private Set<Long> categoryIds = new HashSet<>();

    @ElementCollection
    @CollectionTable(name = "coupon_products", joinColumns = @JoinColumn(name = "coupon_id"))
    @Column(name = "product_id", nullable = false)
    private Set<Long> productIds = new HashSet<>();

    protected Coupon() {
        // Required by JPA.
    }

    public Coupon(String code, CouponTerms terms) {
        this.code = Objects.requireNonNull(code);
        update(terms);
    }

    public void update(CouponTerms terms) {
        this.description = terms.description();
        this.type = terms.type();
        this.percentOff = terms.percentOff();
        this.amountOffMinor = minor(terms.amountOff());
        this.minOrderValueMinor = terms.minOrderValue() == null ? 0 : terms.minOrderValue().amountMinor();
        this.maxDiscountMinor = minor(terms.maxDiscount());
        this.validFrom = terms.validFrom();
        this.validTo = terms.validTo();
        this.usageLimitTotal = terms.usageLimitTotal();
        this.usageLimitPerUser = terms.usageLimitPerUser();
        this.firstOrderOnly = terms.firstOrderOnly();
        this.active = terms.active();
        replace(this.categoryIds, terms.categoryIds());
        replace(this.productIds, terms.productIds());
    }

    public boolean isLive(Instant now) {
        return active && deletedAt == null && (validFrom == null || !now.isBefore(validFrom))
                && (validTo == null || now.isBefore(validTo));
    }

    public boolean appliesTo(Long productId, Set<Long> productCategoryIds) {
        return (categoryIds.isEmpty() && productIds.isEmpty()) || productIds.contains(productId)
                || !Collections.disjoint(categoryIds, productCategoryIds);
    }

    /**
     * The discount on {@code eligible} goods: rounded half up to the cent, capped, and never more than the
     * goods are worth.
     */
    public Money discountOn(Money eligible) {
        Money discount = type == CouponType.PERCENTAGE
                ? eligible.multiply(percentOff.movePointLeft(2), RoundingMode.HALF_UP)
                : Money.ofMinor(amountOffMinor, currency);
        if (maxDiscountMinor != null) {
            discount = min(discount, Money.ofMinor(maxDiscountMinor, currency));
        }
        return min(discount, eligible);
    }

    public Money minOrderValue() {
        return Money.ofMinor(minOrderValueMinor, currency);
    }

    public Set<Long> getCategoryIds() {
        return Collections.unmodifiableSet(categoryIds);
    }

    public Set<Long> getProductIds() {
        return Collections.unmodifiableSet(productIds);
    }

    public void softDelete(Instant now) {
        this.deletedAt = now;
        this.active = false;
    }

    private static Money min(Money a, Money b) {
        return a.isGreaterThan(b) ? b : a;
    }

    private static Long minor(Money money) {
        return money == null ? null : money.amountMinor();
    }

    private static void replace(Set<Long> target, Set<Long> values) {
        target.retainAll(values);
        target.addAll(values);
    }

    /**
     * Validated coupon fields.
     */
    public record CouponTerms(String description, CouponType type, BigDecimal percentOff, Money amountOff,
                              Money minOrderValue, Money maxDiscount, Instant validFrom, Instant validTo,
                              Integer usageLimitTotal, Integer usageLimitPerUser, boolean firstOrderOnly, boolean active,
                              Set<Long> categoryIds, Set<Long> productIds) {
    }
}
