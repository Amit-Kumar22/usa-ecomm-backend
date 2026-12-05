package com.biharibazaar.api.stockalert.service;

import com.biharibazaar.api.catalog.service.StorefrontCatalog;
import com.biharibazaar.api.catalog.service.StorefrontVariant;
import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.inventory.service.StockAvailabilityService;
import com.biharibazaar.api.inventory.service.StockStatus;
import com.biharibazaar.api.stockalert.domain.StockAlertStatus;
import com.biharibazaar.api.stockalert.domain.StockAlertSubscription;
import com.biharibazaar.api.stockalert.dto.StockAlertRequest;
import com.biharibazaar.api.stockalert.dto.StockAlertResponse;
import com.biharibazaar.api.stockalert.repository.StockAlertSubscriptionRepository;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.service.UserLookup;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class StockAlertServiceImpl implements StockAlertService {

    static final int MAX_ACTIVE_ALERTS = 50;

    private final StockAlertSubscriptionRepository repository;
    private final StorefrontCatalog catalog;
    private final StockAvailabilityService stockAvailability;
    private final UserLookup userLookup;

    @Override
    @Transactional
    public StockAlertResponse subscribe(String userPublicId, StockAlertRequest request) {
        User user = userLookup.requireActiveCaller(userPublicId);
        StorefrontVariant variant = catalog.variantByPublicId(request.variantId().strip())
                .filter(StorefrontVariant::purchasable)
                .orElseThrow(() -> NotFoundException.of("Variant", request.variantId()));
        StockStatus stock = stockAvailability.statusByVariantId(List.of(variant.id()))
                .getOrDefault(variant.id(), StockStatus.OUT_OF_STOCK);
        StockAlertSubscription subscription = repository.findByUserIdAndVariantId(user.getId(), variant.id()).orElse(null);
        if (subscription != null && subscription.getStatus() == StockAlertStatus.ACTIVE) {
            return view(subscription, variant, stock);
        }
        if (stock != StockStatus.OUT_OF_STOCK) {
            throw new ConflictException(ErrorCode.VARIANT_IN_STOCK, "This item is in stock. Add it to your cart instead.");
        }
        if (repository.countByUserIdAndStatus(user.getId(), StockAlertStatus.ACTIVE) >= MAX_ACTIVE_ALERTS) {
            throw new BusinessRuleException(ErrorCode.STOCK_ALERT_LIMIT_REACHED,
                    "You can wait for at most " + MAX_ACTIVE_ALERTS + " items at a time. Remove an alert first.");
        }
        if (subscription == null) {
            subscription = repository.saveAndFlush(new StockAlertSubscription(user.getId(), variant.id()));
        } else {
            subscription.activate();
        }
        return view(subscription, variant, stock);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<StockAlertResponse> list(String userPublicId, int page, int size) {
        User user = userLookup.requireActiveCaller(userPublicId);
        Page<StockAlertSubscription> alerts = repository.findByUserIdAndStatusInOrderByIdDesc(user.getId(),
                Set.of(StockAlertStatus.ACTIVE, StockAlertStatus.NOTIFIED), PageRequest.of(page, size));
        List<Long> variantIds = alerts.getContent().stream().map(StockAlertSubscription::getVariantId).toList();
        Map<Long, StorefrontVariant> variants = catalog.variantsByIds(variantIds);
        Map<Long, StockStatus> stock = stockAvailability.statusByVariantId(variantIds);
        return PageResponse.of(alerts, alert -> view(alert, variants.get(alert.getVariantId()),
                stock.getOrDefault(alert.getVariantId(), StockStatus.OUT_OF_STOCK)));
    }

    @Override
    @Transactional
    public void cancel(String userPublicId, String alertPublicId) {
        User user = userLookup.requireActiveCaller(userPublicId);
        repository.findByPublicIdAndUserId(alertPublicId, user.getId())
                .filter(alert -> alert.getStatus() != StockAlertStatus.CANCELLED)
                .orElseThrow(() -> NotFoundException.of("Stock alert", alertPublicId))
                .cancel();
    }

    private static StockAlertResponse view(StockAlertSubscription alert, StorefrontVariant variant, StockStatus stock) {
        return new StockAlertResponse(alert.getPublicId(), variant.publicId(), variant.sku(), variant.productPublicId(),
                variant.productSlug(), variant.productName(), variant.variantName(), variant.imageUrl(), alert.getStatus(),
                variant.purchasable() ? stock : StockStatus.OUT_OF_STOCK, alert.getCreatedAt(), alert.getNotifiedAt());
    }
}
