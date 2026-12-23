package com.biharibazaar.api.combo.service;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.catalog.service.StorefrontCatalog;
import com.biharibazaar.api.catalog.service.StorefrontVariant;
import com.biharibazaar.api.combo.domain.ComboItem;
import com.biharibazaar.api.combo.domain.ComboOffer;
import com.biharibazaar.api.combo.dto.ComboResponse;
import com.biharibazaar.api.common.money.Currencies;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.inventory.service.StockAvailabilityService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Builds combo responses with current prices and stock.
 */
@Component
@RequiredArgsConstructor
class ComboViews {

    private final StorefrontCatalog catalog;
    private final StockAvailabilityService stock;

    List<ComboResponse> responses(Collection<ComboOffer> combos) {
        List<Long> ids = combos.stream().flatMap(combo -> combo.getItems().stream()).map(ComboItem::variantId).distinct().toList();
        Map<Long, StorefrontVariant> variants = catalog.variantsByIds(ids);
        Map<Long, Long> sellable = stock.sellableQuantities(ids);
        return combos.stream().map(combo -> response(combo, variants, sellable)).toList();
    }

    ComboResponse response(ComboOffer combo) {
        return responses(List.of(combo)).getFirst();
    }

    /**
     * True when every item of the combo can be shown and sold.
     */
    static boolean purchasable(ComboOffer combo, Map<Long, StorefrontVariant> variants) {
        return combo.getItems().stream().allMatch(item -> variants.containsKey(item.variantId())
                && variants.get(item.variantId()).purchasable());
    }

    private static ComboResponse response(ComboOffer combo, Map<Long, StorefrontVariant> variants, Map<Long, Long> sellable) {
        Money zero = Money.zero(Currencies.SELLING);
        Money regular = zero;
        Money setPrice = zero;
        boolean available = true;
        List<ComboResponse.Item> items = new java.util.ArrayList<>();
        for (ComboItem item : combo.getItems()) {
            StorefrontVariant v = variants.get(item.variantId());
            if (v == null) {
                available = false;
                continue;
            }
            boolean itemAvailable = v.purchasable() && sellable.getOrDefault(v.id(), 0L) >= item.quantity();
            available &= itemAvailable;
            regular = regular.plus(v.regularPrice().times(item.quantity()));
            setPrice = setPrice.plus(v.price().times(item.quantity()));
            items.add(new ComboResponse.Item(v.publicId(), v.productPublicId(), v.productSlug(), v.productName(),
                    v.variantName(), v.imageUrl(), item.quantity(), MoneyResponse.of(v.price()),
                    MoneyResponse.of(v.regularPrice()), itemAvailable));
        }
        Money saving = combo.discountPerSet(setPrice);
        return new ComboResponse(combo.getPublicId(), combo.getSlug(), combo.getName(), combo.getDescription(),
                combo.getImageUrl(), combo.getDiscountType(), combo.getPercentOff(),
                combo.getAmountOffMinor() == null ? null : MoneyResponse.of(Money.ofMinor(combo.getAmountOffMinor(),
                        combo.getCurrency())),
                items, MoneyResponse.of(regular), MoneyResponse.of(setPrice), MoneyResponse.of(setPrice.minus(saving)),
                MoneyResponse.of(saving), available, combo.getValidFrom(), combo.getValidTo(), combo.isActive(),
                combo.getSortOrder());
    }
}
