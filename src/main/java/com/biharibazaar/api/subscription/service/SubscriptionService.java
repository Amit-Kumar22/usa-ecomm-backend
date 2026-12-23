package com.biharibazaar.api.subscription.service;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.catalog.service.StorefrontCatalog;
import com.biharibazaar.api.catalog.service.StorefrontVariant;
import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.common.money.Currencies;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.common.text.SlugGenerator;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.security.CurrentUser;
import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.subscription.domain.Subscription;
import com.biharibazaar.api.subscription.domain.SubscriptionBox;
import com.biharibazaar.api.subscription.domain.SubscriptionPlan;
import com.biharibazaar.api.subscription.domain.SubscriptionSettings;
import com.biharibazaar.api.subscription.domain.SubscriptionStatus;
import com.biharibazaar.api.subscription.dto.PlanRequest;
import com.biharibazaar.api.subscription.dto.PlanResponse;
import com.biharibazaar.api.subscription.dto.SubscribeRequest;
import com.biharibazaar.api.subscription.dto.SubscriptionResponse;
import com.biharibazaar.api.subscription.dto.SubscriptionSettingsRequest;
import com.biharibazaar.api.subscription.dto.SubscriptionSettingsResponse;
import com.biharibazaar.api.subscription.repository.SubscriptionBoxRepository;
import com.biharibazaar.api.subscription.repository.SubscriptionPlanRepository;
import com.biharibazaar.api.subscription.repository.SubscriptionRepository;
import com.biharibazaar.api.subscription.repository.SubscriptionSettingsRepository;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.repository.UserRepository;
import com.biharibazaar.api.user.service.UserLookup;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Plans, customers' subscriptions and the settings.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SubscriptionService {

    static final ZoneId SHOP_ZONE = ZoneId.of("America/New_York");

    private final SubscriptionPlanRepository plans;
    private final SubscriptionRepository subscriptions;
    private final SubscriptionBoxRepository boxes;
    private final SubscriptionSettingsRepository settingsRepository;
    private final StorefrontCatalog catalog;
    private final UserLookup userLookup;
    private final UserRepository users;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    // ------------------------------------------------------------------ settings

    @Transactional(readOnly = true)
    public SubscriptionSettingsResponse settings() {
        return settingsView(currentSettings());
    }

    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional
    public SubscriptionSettingsResponse updateSettings(SubscriptionSettingsRequest r) {
        SubscriptionSettings s = currentSettings();
        s.update(r.enabled(), r.payWithinDays(), r.maxActivePerCustomer(), CurrentUser.publicId(), Instant.now(clock));
        log.info("Subscription settings changed by {}", CurrentUser.publicId());
        return settingsView(s);
    }

    SubscriptionSettings currentSettings() {
        return settingsRepository.findById(SubscriptionSettings.ID)
                .orElseThrow(() -> new IllegalStateException("subscription_settings row is missing"));
    }

    // ------------------------------------------------------------------ plans

    @Transactional(readOnly = true)
    public List<PlanResponse> activePlans() {
        if (!currentSettings().isEnabled()) {
            return List.of();
        }
        return plans.findByActiveTrueOrderByNameAsc().stream().map(this::planView).toList();
    }

    @Transactional(readOnly = true)
    public PlanResponse activePlan(String slug) {
        return plans.findBySlug(slug).filter(SubscriptionPlan::isActive).filter(p -> currentSettings().isEnabled())
                .map(this::planView).orElseThrow(() -> NotFoundException.of("Plan", slug));
    }

    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    @Transactional(readOnly = true)
    public List<PlanResponse> allPlans() {
        return plans.findAllByOrderByNameAsc().stream().map(this::planView).toList();
    }

    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional
    public PlanResponse createPlan(PlanRequest r) {
        String slug = SlugGenerator.unique(SlugGenerator.slugify(r.name(), "box"), plans::existsBySlug);
        SubscriptionPlan plan = new SubscriptionPlan(slug);
        apply(plan, r);
        plans.saveAndFlush(plan);
        log.info("Subscription plan {} created by {}", plan.getPublicId(), CurrentUser.publicId());
        return planView(plan);
    }

    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional
    public PlanResponse updatePlan(String planId, PlanRequest r) {
        SubscriptionPlan plan = requirePlan(planId);
        apply(plan, r);
        plans.flush();
        return planView(plan);
    }

    // ------------------------------------------------------------------ customer

    @Transactional
    public SubscriptionResponse subscribe(String userPublicId, SubscribeRequest r) {
        User user = userLookup.requireActiveCaller(userPublicId);
        SubscriptionSettings s = currentSettings();
        if (!s.isEnabled()) {
            throw new BusinessRuleException("Subscriptions are not open right now.");
        }
        SubscriptionPlan plan = plans.findByPublicId(r.planId()).filter(SubscriptionPlan::isActive)
                .orElseThrow(() -> NotFoundException.of("Plan", r.planId()));
        if (subscriptions.countByUserIdAndStatusNot(user.getId(), SubscriptionStatus.CANCELLED)
                >= s.getMaxActivePerCustomer()) {
            throw new ConflictException(ErrorCode.CONFLICT, "You already have the most subscriptions allowed.");
        }
        Subscription saved = subscriptions.saveAndFlush(new Subscription(user.getId(), plan.getId(),
                r.firstBoxOn() == null ? today() : r.firstBoxOn()));
        log.info("User {} subscribed to plan {}", userPublicId, plan.getPublicId());
        return view(saved, plan, false);
    }

    @Transactional(readOnly = true)
    public List<SubscriptionResponse> mine(String userPublicId) {
        User user = userLookup.requireActiveCaller(userPublicId);
        Map<Long, SubscriptionPlan> byId = plansById();
        return subscriptions.findByUserIdOrderByIdDesc(user.getId()).stream()
                .map(sub -> view(sub, byId.get(sub.getPlanId()), false)).toList();
    }

    @Transactional
    public SubscriptionResponse change(String userPublicId, String subscriptionId, String action) {
        User user = userLookup.requireActiveCaller(userPublicId);
        Subscription found = subscriptions.findByPublicIdAndUserId(subscriptionId, user.getId())
                .orElseThrow(() -> NotFoundException.of("Subscription", subscriptionId));
        Subscription sub = subscriptions.findByIdForUpdate(found.getId()).orElseThrow();
        SubscriptionPlan plan = plans.findById(sub.getPlanId()).orElseThrow();
        switch (action) {
            case "pause" -> sub.pause();
            case "resume" -> {
                if (!currentSettings().isEnabled() || !plan.isActive()) {
                    throw new BusinessRuleException("This plan is not open right now.");
                }
                sub.resume(today());
            }
            case "skip" -> sub.skip(plan.getIntervalDays());
            case "cancel" -> sub.cancel(Instant.now(clock));
            default -> throw new IllegalArgumentException(action);
        }
        log.info("Subscription {}: {} by its customer", sub.getPublicId(), action);
        return view(sub, plan, false);
    }

    // ------------------------------------------------------------------ staff

    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    @Transactional(readOnly = true)
    public PageResponse<SubscriptionResponse> list(SubscriptionStatus status, int page, int size) {
        Page<Subscription> found = status == null ? subscriptions.findAllByOrderByIdDesc(PageRequest.of(page, size))
                : subscriptions.findByStatusOrderByIdDesc(status, PageRequest.of(page, size));
        Map<Long, SubscriptionPlan> byId = plansById();
        return PageResponse.of(found, sub -> view(sub, byId.get(sub.getPlanId()), true));
    }

    // ------------------------------------------------------------------ helpers

    LocalDate today() {
        return LocalDate.now(clock.withZone(SHOP_ZONE));
    }

    private void apply(SubscriptionPlan plan, PlanRequest r) {
        Map<Long, Integer> items = new LinkedHashMap<>();
        for (PlanRequest.Item item : r.items()) {
            StorefrontVariant variant = catalog.variantByPublicId(item.variantId()).orElseThrow(() ->
                    ValidationException.ofField("items", "unknown variant " + item.variantId(), "Plan"));
            items.merge(variant.id(), item.quantity(), Integer::sum);
        }
        plan.update(r.name().strip(), blank(r.description()), blank(r.imageUrl()), r.intervalDays(),
                r.discountPercent(), r.active(), items);
    }

    private SubscriptionPlan requirePlan(String planId) {
        return plans.findByPublicId(planId).orElseThrow(() -> NotFoundException.of("Plan", planId));
    }

    private Map<Long, SubscriptionPlan> plansById() {
        return plans.findAll().stream().collect(Collectors.toMap(SubscriptionPlan::getId, Function.identity()));
    }

    PlanResponse planView(SubscriptionPlan plan) {
        Map<Long, StorefrontVariant> variants = catalog.variantsByIds(List.copyOf(plan.getItems().keySet()));
        long total = 0;
        List<PlanResponse.Item> items = new java.util.ArrayList<>();
        for (Map.Entry<Long, Integer> e : plan.getItems().entrySet()) {
            StorefrontVariant v = variants.get(e.getKey());
            if (v == null) {
                continue;
            }
            total += v.price().amountMinor() * e.getValue();
            items.add(new PlanResponse.Item(v.publicId(), v.productName(), v.variantName(), v.productSlug(), v.imageUrl(),
                    e.getValue(), MoneyResponse.of(v.price()), v.purchasable()));
        }
        long boxPrice = BigDecimal.valueOf(total).multiply(BigDecimal.valueOf(100).subtract(plan.getDiscountPercent()))
                .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP).longValue();
        return new PlanResponse(plan.getPublicId(), plan.getName(), plan.getSlug(), plan.getDescription(),
                plan.getImageUrl(), plan.getIntervalDays(), plan.getDiscountPercent(), plan.isActive(), items,
                MoneyResponse.of(Money.ofMinor(total, Currencies.SELLING)),
                MoneyResponse.of(Money.ofMinor(boxPrice, Currencies.SELLING)));
    }

    SubscriptionResponse view(Subscription sub, SubscriptionPlan plan, boolean staff) {
        List<SubscriptionResponse.Box> recent = boxes.findTop6BySubscriptionIdOrderByBoxNumberDesc(sub.getId()).stream()
                .map(this::boxView).toList();
        String customer = staff ? users.findById(sub.getUserId()).map(User::getPublicId).orElse(null) : null;
        return new SubscriptionResponse(sub.getPublicId(), plan.getPublicId(), plan.getName(), plan.getSlug(),
                plan.getIntervalDays(), sub.getStatus(), sub.getNextBoxOn(), sub.getBoxes(), recent, customer,
                sub.getCreatedAt(), sub.getCancelledAt());
    }

    private SubscriptionResponse.Box boxView(SubscriptionBox box) {
        String code = null;
        LocalDate validUntil = null;
        String orderNumber = null;
        if (box.getCouponId() != null) {
            Map<String, Object> coupon = jdbc.queryForMap("SELECT code, valid_to FROM coupons WHERE id = ?",
                    box.getCouponId());
            code = (String) coupon.get("code");
            Object validTo = coupon.get("valid_to");
            validUntil = validTo == null ? null : toInstant(validTo).atZone(SHOP_ZONE).toLocalDate();
            orderNumber = jdbc.query("""
                    SELECT o.order_number FROM coupon_redemptions r JOIN orders o ON o.id = r.order_id
                    WHERE r.coupon_id = ? AND r.released_at IS NULL LIMIT 1""", (rs, i) -> rs.getString(1),
                    box.getCouponId()).stream().findFirst().orElse(null);
        }
        return new SubscriptionResponse.Box(box.getPublicId(), box.getBoxNumber(), box.getDueOn(), code, validUntil,
                box.getItemsAdded(), box.getItemsMissing(), orderNumber);
    }

    private static Instant toInstant(Object value) {
        if (value instanceof Timestamp ts) {
            return ts.toInstant();
        }
        if (value instanceof java.time.LocalDateTime ldt) {
            return ldt.toInstant(java.time.ZoneOffset.UTC);
        }
        return (Instant) value;
    }

    private static SubscriptionSettingsResponse settingsView(SubscriptionSettings s) {
        return new SubscriptionSettingsResponse(s.isEnabled(), s.getPayWithinDays(), s.getMaxActivePerCustomer());
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
