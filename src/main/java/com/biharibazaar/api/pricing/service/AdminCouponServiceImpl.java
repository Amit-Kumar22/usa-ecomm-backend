package com.biharibazaar.api.pricing.service;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.catalog.repository.CategoryRepository;
import com.biharibazaar.api.catalog.repository.ProductRepository;
import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.FieldErrorItem;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.common.money.Currencies;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.common.web.SortWhitelist;
import com.biharibazaar.api.pricing.domain.Coupon;
import com.biharibazaar.api.pricing.domain.CouponType;
import com.biharibazaar.api.pricing.dto.CouponRequest;
import com.biharibazaar.api.pricing.dto.CouponResponse;
import com.biharibazaar.api.pricing.repository.CouponRedemptionRepository;
import com.biharibazaar.api.pricing.repository.CouponRepository;
import com.biharibazaar.api.security.Role;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@PreAuthorize(Role.HAS_ADMIN)
public class AdminCouponServiceImpl implements AdminCouponService {

    private static final Set<String> SORT = Set.of("code", "createdAt", "validFrom", "validTo");

    private final CouponRepository couponRepository;
    private final CouponRedemptionRepository redemptionRepository;
    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<CouponResponse> search(String query, Boolean active, Pageable pageable) {
        SortWhitelist.require(pageable.getSort(), SORT);
        Specification<Coupon> spec = Specification.allOf(
                (root, q, cb) -> cb.isNull(root.get("deletedAt")),
                active == null ? null : (root, q, cb) -> cb.equal(root.get("active"), active),
                query == null || query.isBlank() ? null : (root, q, cb) -> cb.greaterThan(
                        cb.locate(root.get("code"), CouponServiceImpl.normalize(query)), 0));
        return PageResponse.of(couponRepository.findAll(spec, pageable), this::response);
    }

    @Override
    @Transactional(readOnly = true)
    public CouponResponse get(String couponPublicId) {
        return response(require(couponPublicId));
    }

    @Override
    @Transactional
    public CouponResponse create(CouponRequest request) {
        String code = CouponServiceImpl.normalize(request.code());
        if (couponRepository.existsByCode(code)) {
            throw new ConflictException(ErrorCode.COUPON_CODE_ALREADY_EXISTS,
                    "Coupon " + code + " already exists or existed before.");
        }
        Coupon coupon = couponRepository.saveAndFlush(new Coupon(code, terms(request)));
        log.info("Created coupon {}", code);
        return response(coupon);
    }

    @Override
    @Transactional
    public CouponResponse update(String couponPublicId, CouponRequest request) {
        Coupon coupon = require(couponPublicId);
        if (!coupon.getCode().equals(CouponServiceImpl.normalize(request.code()))) {
            throw ValidationException.ofField("code", "cannot be changed", "Immutable");
        }
        coupon.update(terms(request));
        log.info("Updated coupon {}", coupon.getCode());
        return response(couponRepository.saveAndFlush(coupon));
    }

    @Override
    @Transactional
    public void delete(String couponPublicId) {
        Coupon coupon = require(couponPublicId);
        coupon.softDelete(Instant.now(clock));
        log.info("Deleted coupon {}", coupon.getCode());
    }

    private Coupon.CouponTerms terms(CouponRequest r) {
        List<FieldErrorItem> errors = new ArrayList<>();
        boolean percentage = r.type() == CouponType.PERCENTAGE;
        if (percentage == (r.percentOff() == null)) {
            errors.add(new FieldErrorItem("percentOff", percentage ? "is required" : "only for PERCENTAGE coupons", "CouponType"));
        }
        if (percentage == (r.amountOff() != null)) {
            errors.add(new FieldErrorItem("amountOff", percentage ? "only for FLAT coupons" : "is required", "CouponType"));
        }
        if (r.validFrom() != null && r.validTo() != null && !r.validFrom().isBefore(r.validTo())) {
            errors.add(new FieldErrorItem("validTo", "must be after validFrom", "DateRange"));
        }
        Set<String> categoryIds = r.categoryIds() == null ? Set.of() : r.categoryIds();
        Set<String> productIds = r.productIds() == null ? Set.of() : r.productIds();
        Set<Long> categories = ids(categoryIds.isEmpty() ? List.of()
                : categoryRepository.findByPublicIdInAndDeletedAtIsNull(categoryIds));
        Set<Long> products = ids(productIds.isEmpty() ? List.of()
                : productRepository.findByPublicIdInAndDeletedAtIsNull(productIds));
        // An unknown id must not be dropped: without restrictions the coupon would apply to everything.
        if (categories.size() != categoryIds.size()) {
            errors.add(new FieldErrorItem("categoryIds", "contains an unknown category", "Exists"));
        }
        if (products.size() != productIds.size()) {
            errors.add(new FieldErrorItem("productIds", "contains an unknown product", "Exists"));
        }
        if (!errors.isEmpty()) {
            throw new ValidationException("The coupon is not valid.", errors);
        }
        return new Coupon.CouponTerms(r.description() == null || r.description().isBlank() ? null : r.description().strip(),
                r.type(), r.percentOff(), usd(r.amountOff()), usd(r.minOrderValue()), usd(r.maxDiscount()), r.validFrom(),
                r.validTo(), r.usageLimitTotal(), r.usageLimitPerUser(), Boolean.TRUE.equals(r.firstOrderOnly()),
                r.active() == null || r.active(), categories, products);
    }

    private CouponResponse response(Coupon c) {
        return new CouponResponse(c.getPublicId(), c.getCode(), c.getDescription(), c.getType(), c.getPercentOff(),
                money(c.getAmountOffMinor()), MoneyResponse.of(c.minOrderValue()), money(c.getMaxDiscountMinor()),
                c.getValidFrom(), c.getValidTo(), c.getUsageLimitTotal(), c.getUsageLimitPerUser(), c.isFirstOrderOnly(),
                publicIds(c.getCategoryIds().isEmpty() ? List.of() : categoryRepository.findAllById(c.getCategoryIds())),
                publicIds(c.getProductIds().isEmpty() ? List.of() : productRepository.findAllById(c.getProductIds())),
                c.isActive(), redemptionRepository.countByCouponIdAndReleasedAtIsNull(c.getId()), c.getCreatedAt(),
                c.getUpdatedAt());
    }

    private Coupon require(String publicId) {
        return couponRepository.findByPublicIdAndDeletedAtIsNull(publicId)
                .orElseThrow(() -> NotFoundException.of("Coupon", publicId));
    }

    private static Set<Long> ids(List<? extends BaseEntity> entities) {
        return entities.stream().map(BaseEntity::getId).collect(Collectors.toSet());
    }

    private static List<String> publicIds(List<? extends BaseEntity> entities) {
        return entities.stream().map(BaseEntity::getPublicId).sorted().toList();
    }

    private static Money usd(BigDecimal amount) {
        return amount == null ? null : Money.ofMajor(amount, Currencies.SELLING);
    }

    private static MoneyResponse money(Long minor) {
        return minor == null ? null : MoneyResponse.of(Money.ofMinor(minor, Currencies.SELLING));
    }
}
