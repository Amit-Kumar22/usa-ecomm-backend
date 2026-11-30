package com.biharibazaar.api.cart.service;

import com.biharibazaar.api.cart.config.CartProperties;
import com.biharibazaar.api.cart.domain.WishlistItem;
import com.biharibazaar.api.cart.dto.WishlistItemResponse;
import com.biharibazaar.api.cart.repository.WishlistRepository;
import com.biharibazaar.api.catalog.service.StorefrontCatalog;
import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.service.UserLookup;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class WishlistServiceImpl implements WishlistService {

    private final WishlistRepository repository;
    private final StorefrontCatalog catalog;
    private final UserLookup userLookup;
    private final CartProperties properties;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<WishlistItemResponse> list(String userPublicId, int page, int size) {
        User user = userLookup.requireActiveCaller(userPublicId);
        Page<WishlistItem> items = repository.findLive(user.getId(), PageRequest.of(page, size));
        Map<Long, StorefrontCatalog.ProductCard> cards =
                catalog.cards(items.getContent().stream().map(WishlistItem::getProductId).toList());
        return PageResponse.of(items, item -> {
            StorefrontCatalog.ProductCard card = cards.get(item.getProductId());
            return new WishlistItemResponse(card.product(), card.available(), item.getAddedAt());
        });
    }

    @Override
    @Transactional
    public void add(String userPublicId, String productPublicId) {
        User user = userLookup.requireActiveCaller(userPublicId);
        Long productId = catalog.visibleProductId(productPublicId)
                .orElseThrow(() -> NotFoundException.of("Product", productPublicId));
        if (repository.existsByUserIdAndProductIdAndDeletedAtIsNull(user.getId(), productId)) {
            return;
        }
        if (repository.countByUserIdAndDeletedAtIsNull(user.getId()) >= properties.maxWishlistItems()) {
            throw new BusinessRuleException(ErrorCode.WISHLIST_LIMIT_REACHED,
                    "A wishlist can hold at most " + properties.maxWishlistItems() + " products.");
        }
        repository.add(UUID.randomUUID().toString(), user.getId(), productId, Instant.now(clock), user.getPublicId());
    }

    @Override
    @Transactional
    public void remove(String userPublicId, String productPublicId) {
        User user = userLookup.requireActiveCaller(userPublicId);
        repository.remove(user.getId(), productPublicId, Instant.now(clock));
    }
}
