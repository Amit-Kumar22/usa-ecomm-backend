package com.biharibazaar.api.stockalert.service;

import com.biharibazaar.api.catalog.service.StorefrontCatalog;
import com.biharibazaar.api.catalog.service.StorefrontVariant;
import com.biharibazaar.api.inventory.event.VariantRestockedEvent;
import com.biharibazaar.api.inventory.service.StockAvailabilityService;
import com.biharibazaar.api.inventory.service.StockStatus;
import com.biharibazaar.api.notification.NotificationService;
import com.biharibazaar.api.stockalert.domain.StockAlertStatus;
import com.biharibazaar.api.stockalert.domain.StockAlertSubscription;
import com.biharibazaar.api.stockalert.repository.StockAlertSubscriptionRepository;
import com.biharibazaar.api.user.service.UserRecipients;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Tells everyone waiting for a variant once it can be bought. Runs in the outbox delivery transaction, so
 * marking a subscription NOTIFIED and queueing its message commit together and happen once.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BackInStockListener {

    private static final int BATCH = 200;

    private final StockAlertSubscriptionRepository repository;
    private final StorefrontCatalog catalog;
    private final StockAvailabilityService stockAvailability;
    private final UserRecipients userRecipients;
    private final NotificationService notificationService;
    private final Clock clock;

    @EventListener
    public void onRestocked(VariantRestockedEvent event) {
        StorefrontVariant variant = catalog.variantsByIds(List.of(event.variantId())).get(event.variantId());
        if (variant == null || !variant.purchasable()) {
            return;
        }
        StockStatus stock = stockAvailability.statusByVariantId(List.of(variant.id()))
                .getOrDefault(variant.id(), StockStatus.OUT_OF_STOCK);
        if (stock == StockStatus.OUT_OF_STOCK) {
            return;
        }
        Instant now = Instant.now(clock);
        int notified = 0;
        List<StockAlertSubscription> waiting;
        do {
            waiting = repository.findForUpdate(variant.id(), StockAlertStatus.ACTIVE, PageRequest.of(0, BATCH));
            for (StockAlertSubscription subscription : waiting) {
                subscription.notified(now);
                userRecipients.forUser(subscription.getUserId()).ifPresent(recipient -> notificationService.sendBackInStock(
                        recipient, new NotificationService.BackInStock(subscription.getPublicId(), now,
                                variant.productPublicId(), variant.productSlug(), variant.productName(),
                                variant.variantName())));
                notified++;
            }
            repository.flush();
        } while (waiting.size() == BATCH);
        if (notified > 0) {
            log.info("Told {} customer(s) that {} is back in stock", notified, variant.sku());
        }
    }
}
