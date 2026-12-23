package com.biharibazaar.api.pricealert.service;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.catalog.service.StorefrontCatalog;
import com.biharibazaar.api.catalog.service.StorefrontVariant;
import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.FieldErrorItem;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.common.money.Currencies;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.notification.NotificationService;
import com.biharibazaar.api.pricealert.domain.PriceAlert;
import com.biharibazaar.api.pricealert.domain.PriceAlertStatus;
import com.biharibazaar.api.pricealert.dto.PriceAlertRequest;
import com.biharibazaar.api.pricealert.dto.PriceAlertResponse;
import com.biharibazaar.api.pricealert.repository.PriceAlertRepository;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.service.UserLookup;
import com.biharibazaar.api.user.service.UserRecipients;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class PriceAlertService {

    static final int MAX_ACTIVE_ALERTS = 50;
    static final int BATCH = 200;

    private final PriceAlertRepository repository;
    private final StorefrontCatalog catalog;
    private final UserLookup userLookup;
    private final UserRecipients userRecipients;
    private final NotificationService notificationService;
    private final TransactionTemplate transactions;
    private final Clock clock;

    @Transactional
    public PriceAlertResponse watch(String userPublicId, PriceAlertRequest request) {
        User user = userLookup.requireActiveCaller(userPublicId);
        StorefrontVariant variant = catalog.variantByPublicId(request.variantId().strip())
                .filter(StorefrontVariant::purchasable)
                .orElseThrow(() -> NotFoundException.of("Variant", request.variantId()));
        long current = variant.price().amountMinor();
        Long target = request.targetPrice() == null ? null
                : Money.ofMajor(request.targetPrice(), Currencies.SELLING).amountMinor();
        if (target != null && target >= current) {
            throw new ValidationException("The target price must be below the current price.",
                    List.of(new FieldErrorItem("targetPrice", "must be below " + display(current), "PriceAlert")));
        }
        PriceAlert alert = repository.findByUserIdAndVariantId(user.getId(), variant.id()).orElse(null);
        boolean active = alert != null && alert.getStatus() == PriceAlertStatus.ACTIVE;
        if (!active && repository.countByUserIdAndStatus(user.getId(), PriceAlertStatus.ACTIVE) >= MAX_ACTIVE_ALERTS) {
            throw new BusinessRuleException("You can watch at most " + MAX_ACTIVE_ALERTS + " prices. Remove an alert first.");
        }
        if (alert == null) {
            alert = repository.saveAndFlush(new PriceAlert(user.getId(), variant.id(), current, target));
        } else {
            alert.watch(current, target);
        }
        return view(alert, variant);
    }

    @Transactional(readOnly = true)
    public PageResponse<PriceAlertResponse> list(String userPublicId, int page, int size) {
        User user = userLookup.requireActiveCaller(userPublicId);
        Page<PriceAlert> alerts = repository.findByUserIdAndStatusInOrderByIdDesc(user.getId(),
                Set.of(PriceAlertStatus.ACTIVE, PriceAlertStatus.NOTIFIED), PageRequest.of(page, size));
        Map<Long, StorefrontVariant> variants = catalog.variantsByIds(
                alerts.getContent().stream().map(PriceAlert::getVariantId).toList());
        return PageResponse.of(alerts, alert -> view(alert, variants.get(alert.getVariantId())));
    }

    @Transactional
    public void cancel(String userPublicId, String alertId) {
        User user = userLookup.requireActiveCaller(userPublicId);
        repository.findByPublicIdAndUserId(alertId, user.getId())
                .filter(alert -> alert.getStatus() != PriceAlertStatus.CANCELLED)
                .orElseThrow(() -> NotFoundException.of("Price alert", alertId))
                .cancel();
    }

    /** Tells customers whose watched price dropped. Each alert fires once. Returns how many fired. */
    public int notifyDrops() {
        int sent = 0;
        for (Long id : repository.findTriggered(BATCH)) {
            sent += Boolean.TRUE.equals(transactions.execute(status -> fire(id))) ? 1 : 0;
        }
        return sent;
    }

    private boolean fire(Long id) {
        PriceAlert alert = repository.findById(id).orElse(null);
        if (alert == null || alert.getStatus() != PriceAlertStatus.ACTIVE) {
            return false;
        }
        StorefrontVariant variant = catalog.variantsByIds(List.of(alert.getVariantId())).get(alert.getVariantId());
        if (variant == null || !variant.purchasable() || !alert.isMetBy(variant.price().amountMinor())) {
            return false;
        }
        Instant now = Instant.now(clock);
        long price = variant.price().amountMinor();
        alert.markNotified(price, now);
        userRecipients.forUser(alert.getUserId()).ifPresent(recipient -> notificationService.sendPriceDrop(recipient,
                new NotificationService.PriceDrop(alert.getPublicId(), now, variant.productPublicId(), variant.productSlug(),
                        variant.productName(), variant.variantName(), display(alert.getReferencePriceMinor()),
                        display(price))));
        log.info("Price alert {} fired at {}", alert.getPublicId(), price);
        return true;
    }

    private static PriceAlertResponse view(PriceAlert alert, StorefrontVariant variant) {
        return new PriceAlertResponse(alert.getPublicId(), variant == null ? null : variant.publicId(),
                variant == null ? null : variant.productPublicId(), variant == null ? null : variant.productSlug(),
                variant == null ? null : variant.productName(), variant == null ? null : variant.variantName(),
                variant == null ? null : variant.imageUrl(), money(alert.getReferencePriceMinor()),
                alert.getTargetPriceMinor() == null ? null : money(alert.getTargetPriceMinor()),
                variant == null ? null : MoneyResponse.of(variant.price()), alert.getStatus(), alert.getCreatedAt(),
                alert.getNotifiedAt());
    }

    private static MoneyResponse money(long minor) {
        return MoneyResponse.of(Money.ofMinor(minor, Currencies.SELLING));
    }

    private static String display(long minor) {
        return "$" + Money.ofMinor(minor, Currencies.SELLING).toMajor().toPlainString();
    }
}
