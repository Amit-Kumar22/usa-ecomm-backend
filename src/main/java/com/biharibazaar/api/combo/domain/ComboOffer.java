package com.biharibazaar.api.combo.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.common.money.Currencies;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.pricing.domain.CouponType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * "Buy these together and save". Each complete set in the cart gets the discount: a percentage of the
 * set's selling price, or a flat amount off each set (never more than the set is worth).
 */
@Getter
@AuditTrail
@Entity
@Table(name = "combo_offers")
public class ComboOffer extends BaseEntity {

    @Column(name = "slug", nullable = false, length = 140)
    private String slug;

    @Column(name = "name", nullable = false, length = 160)
    private String name;

    @Column(name = "description", length = 1000)
    private String description;

    @Column(name = "image_url", length = 500)
    private String imageUrl;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "discount_type", nullable = false, length = 16)
    private CouponType discountType;

    @Column(name = "percent_off", precision = 5, scale = 2)
    private BigDecimal percentOff;

    @Column(name = "amount_off_minor")
    private Long amountOffMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency", nullable = false, length = 3)
    private String currency = Currencies.SELLING;

    @Column(name = "valid_from")
    private Instant validFrom;

    @Column(name = "valid_to")
    private Instant validTo;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "combo_offer_items", joinColumns = @JoinColumn(name = "combo_offer_id"))
    private List<ComboItem> items = new ArrayList<>();

    protected ComboOffer() {
        // Required by JPA.
    }

    public ComboOffer(ComboTerms terms) {
        update(terms);
    }

    public void update(ComboTerms terms) {
        this.slug = Objects.requireNonNull(terms.slug());
        this.name = Objects.requireNonNull(terms.name()).strip();
        this.description = terms.description();
        this.imageUrl = terms.imageUrl();
        this.discountType = Objects.requireNonNull(terms.discountType());
        this.percentOff = terms.discountType() == CouponType.PERCENTAGE ? terms.percentOff() : null;
        this.amountOffMinor = terms.discountType() == CouponType.FLAT ? terms.amountOff().amountMinor() : null;
        this.validFrom = terms.validFrom();
        this.validTo = terms.validTo();
        this.active = terms.active();
        this.sortOrder = terms.sortOrder();
        this.items.clear();
        this.items.addAll(terms.items());
    }

    public List<ComboItem> getItems() {
        return Collections.unmodifiableList(items);
    }

    public boolean isLive(Instant now) {
        return active && deletedAt == null && (validFrom == null || !now.isBefore(validFrom))
                && (validTo == null || now.isBefore(validTo));
    }

    /**
     * The saving on one set worth {@code setPrice}: rounded half up to the cent, never more than the set.
     */
    public Money discountPerSet(Money setPrice) {
        Money discount = discountType == CouponType.PERCENTAGE
                ? setPrice.multiply(percentOff.movePointLeft(2), RoundingMode.HALF_UP)
                : Money.ofMinor(amountOffMinor, currency);
        return discount.isGreaterThan(setPrice) ? setPrice : discount;
    }

    public void softDelete(Instant now) {
        this.deletedAt = now;
        this.active = false;
        this.slug = slug.length() > 100 ? slug.substring(0, 100) : slug;
        this.slug = this.slug + "-deleted-" + now.toEpochMilli();
    }

    public record ComboTerms(String slug, String name, String description, String imageUrl, CouponType discountType,
                             BigDecimal percentOff, Money amountOff, Instant validFrom, Instant validTo, boolean active,
                             int sortOrder, List<ComboItem> items) {
    }
}
