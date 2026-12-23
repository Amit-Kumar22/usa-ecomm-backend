package com.biharibazaar.api.giftcard.service;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.FieldErrorItem;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.common.money.Currencies;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.giftcard.domain.GiftCard;
import com.biharibazaar.api.giftcard.domain.GiftCardSettings;
import com.biharibazaar.api.giftcard.domain.GiftCardStatus;
import com.biharibazaar.api.giftcard.dto.GiftCardCheckResponse;
import com.biharibazaar.api.giftcard.dto.GiftCardRedeemResponse;
import com.biharibazaar.api.giftcard.dto.GiftCardResponse;
import com.biharibazaar.api.giftcard.dto.GiftCardSettingsRequest;
import com.biharibazaar.api.giftcard.dto.GiftCardSettingsResponse;
import com.biharibazaar.api.giftcard.dto.IssueGiftCardRequest;
import com.biharibazaar.api.giftcard.dto.IssuedGiftCardResponse;
import com.biharibazaar.api.giftcard.repository.GiftCardRepository;
import com.biharibazaar.api.giftcard.repository.GiftCardSettingsRepository;
import com.biharibazaar.api.notification.NotificationService;
import com.biharibazaar.api.rewards.domain.RewardKind;
import com.biharibazaar.api.rewards.domain.RewardReason;
import com.biharibazaar.api.rewards.domain.RewardTransaction;
import com.biharibazaar.api.rewards.service.RewardsSettingsProvider;
import com.biharibazaar.api.rewards.service.WalletService;
import com.biharibazaar.api.security.CurrentUser;
import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.repository.UserRepository;
import com.biharibazaar.api.user.service.UserLookup;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Issuing, checking and redeeming gift cards, and their settings.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GiftCardService {

    private final GiftCardRepository cards;
    private final GiftCardSettingsRepository settingsRepository;
    private final RewardsSettingsProvider rewardsSettings;
    private final WalletService walletService;
    private final NotificationService notificationService;
    private final UserLookup userLookup;
    private final UserRepository userRepository;
    private final Clock clock;

    // ---------------------------------------------------------------- settings

    @Transactional(readOnly = true)
    public GiftCardSettingsResponse settings() {
        return settingsView(currentSettings());
    }

    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional
    public GiftCardSettingsResponse updateSettings(GiftCardSettingsRequest r) {
        if (r.maxAmount().compareTo(r.minAmount()) < 0) {
            throw new ValidationException("The maximum is below the minimum.",
                    List.of(new FieldErrorItem("maxAmount", "must be at least minAmount", "GiftCard")));
        }
        GiftCardSettings s = currentSettings();
        s.update(r.purchaseEnabled(), minor(r.minAmount()), minor(r.maxAmount()),
                r.presetAmounts().stream().map(a -> a.setScale(2).toPlainString()).collect(Collectors.joining(",")),
                r.validityDays(), CurrentUser.publicId(), Instant.now(clock));
        log.info("Gift card settings changed by {}", CurrentUser.publicId());
        return settingsView(s);
    }

    GiftCardSettings currentSettings() {
        return settingsRepository.findById(GiftCardSettings.ID)
                .orElseThrow(() -> new IllegalStateException("gift_card_settings row is missing"));
    }

    // ---------------------------------------------------------------- admin

    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional
    public IssuedGiftCardResponse issue(IssueGiftCardRequest r) {
        if (r.sendEmail() && (r.recipientEmail() == null || r.recipientEmail().isBlank())) {
            throw new ValidationException("Give an email to send the card to.",
                    List.of(new FieldErrorItem("recipientEmail", "is required to send the card", "GiftCard")));
        }
        Instant now = Instant.now(clock);
        if (r.expiresAt() != null && !r.expiresAt().isAfter(now)) {
            throw new ValidationException("The expiry must be in the future.",
                    List.of(new FieldErrorItem("expiresAt", "must be in the future", "GiftCard")));
        }
        Instant expires = r.expiresAt() != null ? r.expiresAt() : defaultExpiry(now);
        GiftCard.Recipient recipient = new GiftCard.Recipient(blank(r.recipientEmail()), blank(r.recipientName()),
                blank(r.senderName()), blank(r.message()));
        Issued issued = create(minor(r.amount()), "ADMIN", null, expires, recipient, blank(r.note()));
        if (r.sendEmail()) {
            send(issued);
        }
        log.info("Gift card {} ({}) issued by {}", issued.card().getPublicId(), Money.ofMinor(issued.card().getAmountMinor(),
                Currencies.SELLING), CurrentUser.publicId());
        return new IssuedGiftCardResponse(issued.code(), views(List.of(issued.card())).get(0));
    }

    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    @Transactional(readOnly = true)
    public PageResponse<GiftCardResponse> list(GiftCardStatus status, String q, int page, int size) {
        Specification<GiftCard> spec = (root, query, cb) -> cb.conjunction();
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (q != null && !q.isBlank()) {
            String term = q.strip().toLowerCase(Locale.ROOT);
            String last4 = term.length() >= 4 ? GiftCardCodes.last4(term) : term.toUpperCase(Locale.ROOT);
            spec = spec.and((root, query, cb) -> cb.or(cb.like(cb.lower(root.get("recipientEmail")), "%" + term + "%"),
                    cb.equal(root.get("codeLast4"), last4)));
        }
        Page<GiftCard> found = cards.findAll(spec, PageRequest.of(page, size, Sort.by(Sort.Order.desc("id"))));
        List<GiftCardResponse> views = views(found.getContent());
        Map<String, GiftCardResponse> byId = views.stream().collect(Collectors.toMap(GiftCardResponse::giftCardId,
                Function.identity()));
        return PageResponse.of(found, card -> byId.get(card.getPublicId()));
    }

    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    @Transactional(readOnly = true)
    public GiftCardResponse get(String giftCardId) {
        return views(List.of(require(giftCardId))).get(0);
    }

    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional
    public GiftCardResponse disable(String giftCardId, String reason) {
        GiftCard card = cards.findByIdForUpdate(require(giftCardId).getId()).orElseThrow();
        if (card.getStatus() != GiftCardStatus.ACTIVE) {
            throw new ConflictException(ErrorCode.CONFLICT, "Only an unused card can be disabled.");
        }
        card.disable(reason.strip());
        log.info("Gift card {} disabled by {}", card.getPublicId(), CurrentUser.publicId());
        return views(List.of(card)).get(0);
    }

    // ---------------------------------------------------------------- customer

    @Transactional(readOnly = true)
    public GiftCardCheckResponse check(String userPublicId, String code) {
        userLookup.requireActiveCaller(userPublicId);
        GiftCard card = cards.findByCodeHash(GiftCardCodes.hash(code)).orElseThrow(GiftCardService::unknownCode);
        String status = card.getStatus() == GiftCardStatus.ACTIVE && card.isExpired(Instant.now(clock)) ? "EXPIRED"
                : card.getStatus().name();
        return new GiftCardCheckResponse(money(card.getAmountMinor()), status, card.getExpiresAt());
    }

    @Transactional
    public GiftCardRedeemResponse redeem(String userPublicId, String code) {
        User user = userLookup.requireActiveCaller(userPublicId);
        if (!rewardsSettings.current().isStoreCreditEnabled()) {
            throw new BusinessRuleException("Gift cards cannot be redeemed right now. Please try again later.");
        }
        GiftCard card = cards.findByCodeHashForUpdate(GiftCardCodes.hash(code)).orElseThrow(GiftCardService::unknownCode);
        Instant now = Instant.now(clock);
        if (card.getStatus() == GiftCardStatus.REDEEMED) {
            throw new ConflictException(ErrorCode.CONFLICT, "This gift card has already been used.");
        }
        if (card.getStatus() == GiftCardStatus.DISABLED || card.isExpired(now)) {
            throw new BusinessRuleException("This gift card can no longer be used.");
        }
        card.redeem(user.getId(), now);
        long balance = walletService.post(user.getId(), RewardKind.STORE_CREDIT, RewardReason.GIFT_CARD,
                        card.getAmountMinor(), null, "GIFT_CARD:" + card.getId(), "Gift card ending " + card.getCodeLast4(),
                        null).map(RewardTransaction::getBalanceAfter)
                .orElseThrow(() -> new IllegalStateException("Gift card " + card.getPublicId() + " was already credited"));
        log.info("Gift card {} redeemed by user {}", card.getPublicId(), userPublicId);
        return new GiftCardRedeemResponse(money(card.getAmountMinor()), money(balance));
    }

    // ---------------------------------------------------------------- shared

    /** Creates a card with a fresh code. The code is returned once and never stored. */
    Issued create(long amountMinor, String source, Long purchaseId, Instant expiresAt, GiftCard.Recipient recipient,
                  String note) {
        String code = GiftCardCodes.generate();
        GiftCard card = cards.save(new GiftCard(GiftCardCodes.hash(code), GiftCardCodes.last4(code), amountMinor,
                Currencies.SELLING, source, purchaseId, expiresAt, recipient, note));
        return new Issued(card, code);
    }

    void send(Issued issued) {
        GiftCard card = issued.card();
        notificationService.sendGiftCard(new NotificationService.Recipient(card.getRecipientEmail(),
                        card.getRecipientName() == null ? "there" : card.getRecipientName()),
                new NotificationService.GiftCardDelivery(card.getPublicId(), issued.code(),
                        "$" + Money.ofMinor(card.getAmountMinor(), Currencies.SELLING).toMajor().toPlainString(),
                        card.getSenderName(), card.getMessage(), card.getExpiresAt()));
    }

    Instant defaultExpiry(Instant now) {
        Integer days = currentSettings().getValidityDays();
        return days == null ? null : now.plus(Duration.ofDays(days));
    }

    List<GiftCardResponse> views(List<GiftCard> found) {
        Map<Long, String> users = userRepository.findAllById(found.stream().map(GiftCard::getRedeemedByUserId)
                        .filter(Objects::nonNull).distinct().toList()).stream()
                .collect(Collectors.toMap(User::getId, User::getPublicId));
        Instant now = Instant.now(clock);
        return found.stream().map(c -> new GiftCardResponse(c.getPublicId(), c.getCodeLast4(), money(c.getAmountMinor()),
                c.getStatus(), c.getStatus() == GiftCardStatus.ACTIVE && c.isExpired(now), c.getSource(),
                c.getExpiresAt(),
                c.getRecipientEmail(), c.getRecipientName(), c.getSenderName(), c.getMessage(), c.getNote(),
                c.getRedeemedByUserId() == null ? null : users.get(c.getRedeemedByUserId()), c.getRedeemedAt(),
                c.getDisabledReason(), c.getCreatedAt())).toList();
    }

    private GiftCard require(String giftCardId) {
        return cards.findByPublicId(giftCardId).orElseThrow(() -> NotFoundException.of("Gift card", giftCardId));
    }

    private GiftCardSettingsResponse settingsView(GiftCardSettings s) {
        List<MoneyResponse> presets = Arrays.stream(s.getPresetAmounts().split(",")).filter(p -> !p.isBlank())
                .map(p -> MoneyResponse.of(Money.ofMajor(new BigDecimal(p.strip()), Currencies.SELLING))).toList();
        return new GiftCardSettingsResponse(s.isPurchaseEnabled(), money(s.getMinAmountMinor()),
                money(s.getMaxAmountMinor()), presets, s.getValidityDays(), rewardsSettings.current().isStoreCreditEnabled());
    }

    static long minor(BigDecimal amount) {
        return Money.ofMajor(amount, Currencies.SELLING).amountMinor();
    }

    static MoneyResponse money(long minor) {
        return MoneyResponse.of(Money.ofMinor(minor, Currencies.SELLING));
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static ValidationException unknownCode() {
        return new ValidationException("This gift card code is not valid.",
                List.of(new FieldErrorItem("code", "unknown code", "GiftCard")));
    }

    record Issued(GiftCard card, String code) {
    }
}
