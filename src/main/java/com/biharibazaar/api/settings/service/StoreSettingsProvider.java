package com.biharibazaar.api.settings.service;

import com.biharibazaar.api.common.money.Currencies;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.inventory.config.InventoryProperties;
import com.biharibazaar.api.notification.config.NotificationProperties;
import com.biharibazaar.api.order.config.OrderProperties;
import com.biharibazaar.api.pricing.config.PricingProperties;
import com.biharibazaar.api.settings.domain.StoreSettings;
import com.biharibazaar.api.settings.repository.StoreSettingsRepository;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.LoadingCache;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;

/**
 * The settings in force: the saved ones, or the environment defaults when none are saved. Read on every
 * checkout and email, so they are kept in memory for a minute and reloaded at once after a change.
 */
@Component
public class StoreSettingsProvider {

    private static final String KEY = "store";

    private final StoreSettingsRepository repository;
    private final TransactionTemplate transactions;
    private final OrderProperties orderProperties;
    private final PricingProperties pricingProperties;
    private final InventoryProperties inventoryProperties;
    private final NotificationProperties notificationProperties;
    private final LoadingCache<String, Effective> cache;

    public StoreSettingsProvider(StoreSettingsRepository repository, TransactionTemplate transactions,
                                 OrderProperties orderProperties, PricingProperties pricingProperties,
                                 InventoryProperties inventoryProperties, NotificationProperties notificationProperties) {
        this.repository = repository;
        this.transactions = new TransactionTemplate(transactions.getTransactionManager());
        this.transactions.setReadOnly(true);
        this.orderProperties = orderProperties;
        this.pricingProperties = pricingProperties;
        this.inventoryProperties = inventoryProperties;
        this.notificationProperties = notificationProperties;
        this.cache = Caffeine.newBuilder().maximumSize(1).expireAfterWrite(Duration.ofMinutes(1)).build(key -> load());
    }

    public Effective current() {
        return cache.get(KEY);
    }

    public Effective defaults() {
        return new Effective(false, Money.ofMajor(orderProperties.minOrderValue(), Currencies.SELLING),
                pricingProperties.freeShippingThreshold() == null ? null
                        : Money.ofMajor(pricingProperties.freeShippingThreshold(), Currencies.SELLING),
                inventoryProperties.reservationTtl(), notificationProperties.supportEmail(), null, null);
    }

    public void invalidate() {
        cache.invalidateAll();
    }

    private Effective load() {
        StoreSettings saved = transactions.execute(status -> repository.findBySingleton(1).orElse(null));
        return saved == null ? defaults() : of(saved);
    }

    static Effective of(StoreSettings saved) {
        return new Effective(true, saved.minOrderValue(), saved.freeShippingThreshold(), saved.reservationTtl(),
                saved.getSupportEmail(), saved.getSupportWhatsapp(), saved.getUpdatedAt());
    }

    /**
     * @param saved                 false while the environment defaults apply
     * @param freeShippingThreshold null when shipping is never free
     */
    public record Effective(boolean saved, Money minOrderValue, Money freeShippingThreshold, Duration reservationTtl,
                            String supportEmail, String supportWhatsapp, Instant updatedAt) {
    }
}
