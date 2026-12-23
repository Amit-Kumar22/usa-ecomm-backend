package com.biharibazaar.api.combo.service;

import com.biharibazaar.api.cart.dto.AddCartItemRequest;
import com.biharibazaar.api.cart.dto.CartResponse;
import com.biharibazaar.api.cart.service.CartOwner;
import com.biharibazaar.api.cart.service.CartService;
import com.biharibazaar.api.catalog.service.StorefrontCatalog;
import com.biharibazaar.api.catalog.service.StorefrontVariant;
import com.biharibazaar.api.combo.domain.ComboItem;
import com.biharibazaar.api.combo.domain.ComboOffer;
import com.biharibazaar.api.combo.dto.ComboResponse;
import com.biharibazaar.api.combo.repository.ComboOfferRepository;
import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.inventory.service.StockAvailabilityService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Storefront side of combos: browsing them and adding a whole combo to the cart.
 */
@Service
@RequiredArgsConstructor
public class ComboService {

    private final ComboOfferRepository repository;
    private final StorefrontCatalog catalog;
    private final CartService cartService;
    private final StockAvailabilityService stock;
    private final ComboViews views;
    private final Clock clock;

    /**
     * Live combos whose items can all be shown. With a product slug, only combos that include that product.
     */
    @Transactional(readOnly = true)
    public List<ComboResponse> list(String productSlug) {
        List<ComboOffer> live = visible(repository.findLive(Instant.now(clock)));
        if (productSlug != null && !productSlug.isBlank()) {
            Map<Long, StorefrontVariant> variants = variants(live);
            live = live.stream().filter(combo -> combo.getItems().stream()
                    .anyMatch(item -> productSlug.equals(variants.get(item.variantId()).productSlug()))).toList();
        }
        return views.responses(live);
    }

    @Transactional(readOnly = true)
    public ComboResponse get(String slug) {
        return views.response(requireLive(slug));
    }

    /**
     * Adds every item of the combo, {@code sets} times. Stock and per-order limits are checked for all items
     * first, so a combo that cannot be bought adds nothing.
     */
    public CartResponse addToCart(CartOwner owner, String comboId, int sets) {
        ComboOffer combo = repository.findByPublicIdAndDeletedAtIsNull(comboId)
                .filter(found -> found.isLive(Instant.now(clock)))
                .orElseThrow(() -> NotFoundException.of("Combo", comboId));
        Map<Long, StorefrontVariant> variants = catalog.variantsByIds(combo.getItems().stream().map(ComboItem::variantId).toList());
        if (!ComboViews.purchasable(combo, variants)) {
            throw new BusinessRuleException(ErrorCode.PRODUCT_UNAVAILABLE, "Part of this combo is not available right now.");
        }
        Map<Long, Long> sellable = stock.sellableQuantities(variants.keySet());
        for (ComboItem item : combo.getItems()) {
            StorefrontVariant variant = variants.get(item.variantId());
            int wanted = item.quantity() * sets;
            if (sellable.getOrDefault(variant.id(), 0L) < wanted) {
                throw new ConflictException(ErrorCode.INSUFFICIENT_STOCK, "Only " + sellable.getOrDefault(variant.id(), 0L)
                        + " of " + variant.productName() + " (" + variant.variantName() + ") left.");
            }
            if (wanted > variant.maxQtyPerOrder()) {
                throw new BusinessRuleException(ErrorCode.MAX_QUANTITY_EXCEEDED, "You can order at most "
                        + variant.maxQtyPerOrder() + " of " + variant.productName() + " (" + variant.variantName() + ").");
            }
        }
        CartResponse cart = null;
        CartOwner current = owner;
        for (ComboItem item : combo.getItems()) {
            cart = cartService.addItem(current, new AddCartItemRequest(variants.get(item.variantId()).publicId(),
                    item.quantity() * sets));
            if (!current.isUser() && cart.cartToken() != null) {
                current = new CartOwner(null, cart.cartToken());
            }
        }
        return cart;
    }

    private ComboOffer requireLive(String slug) {
        return repository.findBySlugAndDeletedAtIsNull(slug)
                .filter(combo -> combo.isLive(Instant.now(clock)))
                .filter(combo -> ComboViews.purchasable(combo, variants(List.of(combo))))
                .orElseThrow(() -> NotFoundException.of("Combo", slug));
    }

    private List<ComboOffer> visible(List<ComboOffer> combos) {
        Map<Long, StorefrontVariant> variants = variants(combos);
        return combos.stream().filter(combo -> ComboViews.purchasable(combo, variants)).toList();
    }

    private Map<Long, StorefrontVariant> variants(List<ComboOffer> combos) {
        return catalog.variantsByIds(combos.stream().flatMap(combo -> combo.getItems().stream())
                .map(ComboItem::variantId).distinct().toList());
    }
}
