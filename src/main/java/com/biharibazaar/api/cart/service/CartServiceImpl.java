package com.biharibazaar.api.cart.service;

import com.biharibazaar.api.cart.config.CartProperties;
import com.biharibazaar.api.cart.domain.Cart;
import com.biharibazaar.api.cart.domain.CartItem;
import com.biharibazaar.api.cart.dto.AddCartItemRequest;
import com.biharibazaar.api.cart.dto.CartIssue;
import com.biharibazaar.api.cart.dto.CartItemResponse;
import com.biharibazaar.api.cart.dto.CartResponse;
import com.biharibazaar.api.cart.repository.CartRepository;
import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.catalog.service.StorefrontCatalog;
import com.biharibazaar.api.catalog.service.StorefrontVariant;
import com.biharibazaar.api.pricing.service.ComboDiscountSource;
import com.biharibazaar.api.pricing.service.PricingLine;
import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.money.Currencies;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.inventory.service.InsufficientStockException;
import com.biharibazaar.api.inventory.service.StockAvailabilityService;
import com.biharibazaar.api.security.TokenHasher;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.service.UserLookup;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Writes run at READ COMMITTED under a row lock on the cart; see {@link CartStore}.
 */
@Slf4j
@Service
public class CartServiceImpl implements CartService {

    private static final int PURGE_BATCH = 500;

    private final CartRepository cartRepository;
    private final CartStore store;
    private final StorefrontCatalog catalog;
    private final StockAvailabilityService stock;
    private final UserLookup userLookup;
    private final TokenHasher tokenHasher;
    private final CartProperties properties;
    private final Clock clock;
    private final TransactionTemplate writes;
    private final ComboDiscountSource comboDiscounts;

    public CartServiceImpl(CartRepository cartRepository, CartStore store, StorefrontCatalog catalog,
                           StockAvailabilityService stock, UserLookup userLookup, TokenHasher tokenHasher,
                           CartProperties properties, Clock clock, PlatformTransactionManager transactionManager,
                           ComboDiscountSource comboDiscounts) {
        this.cartRepository = cartRepository;
        this.store = store;
        this.catalog = catalog;
        this.stock = stock;
        this.userLookup = userLookup;
        this.tokenHasher = tokenHasher;
        this.properties = properties;
        this.clock = clock;
        this.comboDiscounts = comboDiscounts;
        this.writes = new TransactionTemplate(transactionManager);
        // REQUIRES_NEW because the merge also runs from an after-commit callback of the sign-in transaction.
        this.writes.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.writes.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    @Override
    @Transactional(readOnly = true)
    public CartResponse get(CartOwner owner) {
        Optional<Cart> cart = owner.isUser()
                ? cartRepository.findByUserId(userLookup.requireActiveCaller(owner.userPublicId()).getId())
                : hash(owner.guestToken()).flatMap(cartRepository::findByTokenHash);
        return cart.map(found -> view(found, owner.isUser() ? null : owner.guestToken())).orElseGet(() -> emptyCart(null));
    }

    @Override
    public CartResponse addItem(CartOwner owner, AddCartItemRequest request) {
        return writes.execute(status -> {
            StorefrontVariant variant = requirePurchasable(request.variantId());
            Optional<Cart> locked = lockExisting(owner);
            String guestToken = owner.isUser() ? null : owner.guestToken();
            Cart cart;
            if (locked.isPresent()) {
                cart = locked.get();
            } else {
                // Tokens are always generated here: a client-chosen token would be guessable.
                guestToken = UUID.randomUUID().toString();
                cart = Cart.forGuest(tokenHasher.hash(guestToken), Instant.now(clock));
            }
            int inCart = cart.item(variant.id()).map(CartItem::getQuantity).orElse(0);
            if (inCart == 0 && cart.getItems().size() >= properties.maxLines()) {
                throw new BusinessRuleException(ErrorCode.CART_LIMIT_REACHED,
                        "A cart can hold at most " + properties.maxLines() + " different products.");
            }
            setQuantity(cart, variant, inCart + request.quantity());
            return view(cartRepository.save(cart), guestToken);
        });
    }

    @Override
    public CartResponse updateItem(CartOwner owner, String variantPublicId, int quantity) {
        return writes.execute(status -> {
            Cart cart = lockExisting(owner).orElseThrow(() -> NotFoundException.of("Cart item", variantPublicId));
            CartItem item = requireItem(cart, variantPublicId);
            StorefrontVariant variant = catalog.variantsByIds(List.of(item.getVariantId())).get(item.getVariantId());
            if (!variant.purchasable()) {
                throw unavailable();
            }
            setQuantity(cart, variant, quantity);
            return view(cart, owner.isUser() ? null : owner.guestToken());
        });
    }

    @Override
    public CartResponse removeItem(CartOwner owner, String variantPublicId) {
        return writes.execute(status -> {
            Cart cart = lockExisting(owner).orElseThrow(() -> NotFoundException.of("Cart item", variantPublicId));
            cart.remove(requireItem(cart, variantPublicId).getVariantId(), Instant.now(clock));
            return view(cart, owner.isUser() ? null : owner.guestToken());
        });
    }

    @Override
    public CartResponse clear(CartOwner owner) {
        return writes.execute(status -> lockExisting(owner).map(cart -> {
            cart.clear(Instant.now(clock));
            return emptyCart(owner.isUser() ? null : owner.guestToken());
        }).orElseGet(() -> emptyCart(null)));
    }

    @Override
    public CartResponse acceptPrices(CartOwner owner) {
        return writes.execute(status -> lockExisting(owner).map(cart -> {
            Instant now = Instant.now(clock);
            Map<Long, StorefrontVariant> variants = variants(cart);
            List.copyOf(cart.getItems()).forEach(item -> cart.put(item.getVariantId(), item.getQuantity(),
                    variants.get(item.getVariantId()).price(), now));
            return view(cart, owner.isUser() ? null : owner.guestToken());
        }).orElseGet(() -> emptyCart(null)));
    }

    @Override
    public CartResponse merge(String userPublicId, String guestToken) {
        return writes.execute(status -> {
            User user = userLookup.requireActiveCaller(userPublicId);
            Cart target = store.lockForUser(user);
            hash(guestToken).flatMap(cartRepository::findByTokenHashForUpdate).ifPresent(guest -> {
                Map<Long, Money> prices = guest.getItems().stream()
                        .collect(Collectors.toMap(CartItem::getVariantId, CartItem::getAcceptedPrice));
                store.addAll(target, guest.getItems().stream()
                        .map(item -> new CartLine(item.getVariantId(), item.getQuantity())).toList(), prices);
                cartRepository.delete(guest);
            });
            return view(target, null);
        });
    }

    @Override
    public int purgeIdleGuestCarts() {
        Instant cutoff = Instant.now(clock).minus(properties.guestCartTtl());
        int total = 0;
        int deleted;
        do {
            Integer batch = writes.execute(status -> cartRepository.deleteIdleGuestCarts(cutoff, PURGE_BATCH));
            deleted = batch == null ? 0 : batch;
            total += deleted;
        } while (deleted == PURGE_BATCH);
        if (total > 0) {
            log.info("Deleted {} idle guest cart(s)", total);
        }
        return total;
    }

    /**
     * The owner's cart, locked. A signed-in user always has one; a guest only with a known token.
     */
    private Optional<Cart> lockExisting(CartOwner owner) {
        if (owner.isUser()) {
            return Optional.of(store.lockForUser(userLookup.requireActiveCaller(owner.userPublicId())));
        }
        return hash(owner.guestToken()).flatMap(cartRepository::findByTokenHashForUpdate);
    }

    private void setQuantity(Cart cart, StorefrontVariant variant, int quantity) {
        if (quantity > variant.maxQtyPerOrder()) {
            throw new BusinessRuleException(ErrorCode.MAX_QUANTITY_EXCEEDED,
                    "At most " + variant.maxQtyPerOrder() + " of " + variant.productName() + " (" + variant.variantName()
                            + ") can be ordered at once.");
        }
        long sellable = stock.sellableQuantities(List.of(variant.id())).getOrDefault(variant.id(), 0L);
        if (quantity > sellable) {
            throw new InsufficientStockException(variant.id(), quantity, (int) Math.clamp(sellable, 0L, 99L));
        }
        cart.put(variant.id(), quantity, variant.price(), Instant.now(clock));
    }

    private StorefrontVariant requirePurchasable(String variantPublicId) {
        StorefrontVariant variant = catalog.variantByPublicId(variantPublicId)
                .orElseThrow(() -> NotFoundException.of("Variant", variantPublicId));
        if (!variant.purchasable()) {
            throw unavailable();
        }
        return variant;
    }

    private CartItem requireItem(Cart cart, String variantPublicId) {
        Map<Long, StorefrontVariant> variants = variants(cart);
        return cart.getItems().stream()
                .filter(item -> variants.get(item.getVariantId()).publicId().equals(variantPublicId))
                .findFirst()
                .orElseThrow(() -> NotFoundException.of("Cart item", variantPublicId));
    }

    private Map<Long, StorefrontVariant> variants(Cart cart) {
        return catalog.variantsByIds(cart.getItems().stream().map(CartItem::getVariantId).toList());
    }

    private CartResponse view(Cart cart, String guestToken) {
        Map<Long, StorefrontVariant> variants = variants(cart);
        Map<Long, Long> sellable = stock.sellableQuantities(variants.keySet());
        List<CartItemResponse> items = new ArrayList<>();
        Money subtotal = Money.zero(Currencies.SELLING);
        int count = 0;
        boolean ready = !cart.getItems().isEmpty();
        for (CartItem item : cart.getItems()) {
            StorefrontVariant variant = variants.get(item.getVariantId());
            long available = sellable.getOrDefault(variant.id(), 0L);
            List<CartIssue> issues = CartLineCheck.issues(item.getQuantity(), item.getAcceptedPrice(), variant, available);
            Money lineTotal = variant.price().times(item.getQuantity());
            count += item.getQuantity();
            ready &= issues.stream().noneMatch(CartIssue::blocksCheckout);
            if (variant.purchasable()) {
                subtotal = subtotal.plus(lineTotal);
            }
            items.add(new CartItemResponse(variant.publicId(), variant.sku(), variant.productPublicId(),
                    variant.productSlug(), variant.productName(), variant.variantName(), variant.imageUrl(),
                    item.getQuantity(), MoneyResponse.of(variant.price()),
                    issues.contains(CartIssue.PRICE_CHANGED) ? MoneyResponse.of(item.getAcceptedPrice()) : null,
                    MoneyResponse.of(variant.compareAtPrice()), MoneyResponse.of(lineTotal),
                    CartLineCheck.maxQuantity(variant, available), issues));
        }
        ComboDiscountSource.ComboDiscounts combos = comboDiscounts.apply(cart.getItems().stream()
                .map(item -> variants.get(item.getVariantId()))
                .filter(StorefrontVariant::purchasable)
                .map(variant -> new PricingLine(variant.id(), variant.productId(), variant.categoryIds(), variant.hsCode(),
                        quantityOf(cart, variant.id()), variant.regularPrice(), variant.price()))
                .toList());
        return new CartResponse(guestToken, items, count, MoneyResponse.of(subtotal), MoneyResponse.of(combos.total()),
                combos.applied().stream().map(combo -> new CartResponse.Combo(combo.comboId(), combo.slug(), combo.name(),
                        combo.sets(), MoneyResponse.of(combo.saving()))).toList(), ready);
    }

    private static int quantityOf(Cart cart, Long variantId) {
        return cart.getItems().stream().filter(item -> item.getVariantId().equals(variantId))
                .mapToInt(CartItem::getQuantity).sum();
    }

    private static CartResponse emptyCart(String guestToken) {
        return new CartResponse(guestToken, List.of(), 0, MoneyResponse.of(Money.zero(Currencies.SELLING)),
                MoneyResponse.of(Money.zero(Currencies.SELLING)), List.of(), false);
    }

    private Optional<String> hash(String guestToken) {
        return guestToken == null || guestToken.isBlank() ? Optional.empty() : Optional.of(tokenHasher.hash(guestToken.strip()));
    }

    private static BusinessRuleException unavailable() {
        return new BusinessRuleException(ErrorCode.PRODUCT_UNAVAILABLE, "This product is not available right now.");
    }
}
