package com.biharibazaar.api.giftcard.service;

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
import com.biharibazaar.api.giftcard.domain.GiftCardPurchase;
import com.biharibazaar.api.giftcard.domain.GiftCardPurchaseStatus;
import com.biharibazaar.api.giftcard.domain.GiftCardSettings;
import com.biharibazaar.api.giftcard.domain.GiftCardStatus;
import com.biharibazaar.api.giftcard.dto.GiftCardPurchaseRequest;
import com.biharibazaar.api.giftcard.dto.GiftCardPurchaseResponse;
import com.biharibazaar.api.giftcard.repository.GiftCardPurchaseRepository;
import com.biharibazaar.api.giftcard.repository.GiftCardRepository;
import com.biharibazaar.api.payment.config.PaymentProperties;
import com.biharibazaar.api.payment.domain.PaymentPlatform;
import com.biharibazaar.api.payment.domain.RefundStatus;
import com.biharibazaar.api.payment.gateway.GatewayCapture;
import com.biharibazaar.api.payment.gateway.GatewayOrder;
import com.biharibazaar.api.payment.gateway.GatewayPayment;
import com.biharibazaar.api.payment.gateway.GatewayRefund;
import com.biharibazaar.api.payment.gateway.PaymentGateway;
import com.biharibazaar.api.security.CurrentUser;
import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.service.UserLookup;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Buying a gift card with PayPal: create, approve on PayPal, capture, then the card is issued and emailed.
 * PayPal calls happen outside database transactions; each step is safe to repeat.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GiftCardPurchaseService {

    private final GiftCardPurchaseRepository purchases;
    private final GiftCardRepository cards;
    private final GiftCardService giftCards;
    private final PaymentGateway gateway;
    private final PaymentProperties paymentProperties;
    private final UserLookup userLookup;
    private final TransactionTemplate transactions;
    private final Clock clock;

    public GiftCardPurchaseResponse start(String userPublicId, GiftCardPurchaseRequest r) {
        try {
            gateway.requireConfigured();
        } catch (com.biharibazaar.api.payment.gateway.PaymentGatewayException ex) {
            throw new BusinessRuleException(ErrorCode.PAYMENTS_NOT_CONFIGURED, "PayPal payments are not available right now.");
        }
        PaymentPlatform platform = r.platform() == null ? PaymentPlatform.WEB : r.platform();
        PaymentProperties.ReturnUrls urls = paymentProperties.paypal().urls(platform);
        if (!urls.isComplete()) {
            throw new BusinessRuleException(ErrorCode.PAYMENTS_NOT_CONFIGURED, "PayPal payments are not available right now.");
        }
        long amount = GiftCardService.minor(r.amount());
        GiftCardPurchase purchase = transactions.execute(status -> {
            User user = userLookup.requireActiveCaller(userPublicId);
            GiftCardSettings s = giftCards.currentSettings();
            if (!s.isPurchaseEnabled()) {
                throw new BusinessRuleException("Gift cards cannot be bought right now.");
            }
            if (amount < s.getMinAmountMinor() || amount > s.getMaxAmountMinor()) {
                throw new ValidationException("Choose an amount between $" + GiftCardService.money(s.getMinAmountMinor())
                        .amount() + " and $" + GiftCardService.money(s.getMaxAmountMinor()).amount() + ".",
                        List.of(new FieldErrorItem("amount", "out of range", "GiftCard")));
            }
            return purchases.save(new GiftCardPurchase(user.getId(), amount, Currencies.SELLING,
                    new GiftCard.Recipient(r.recipientEmail().strip(), blank(r.recipientName()), blank(r.senderName()),
                            blank(r.message()))));
        });
        Money total = Money.ofMinor(amount, Currencies.SELLING);
        Money zero = Money.zero(Currencies.SELLING);
        GatewayOrder order = new GatewayOrder(purchase.getPublicId(), "GC-" + purchase.getPublicId().substring(0, 8)
                .toUpperCase(), List.of(new GatewayOrder.Item("Gift card", "GIFT-CARD", 1, total, total)), total, zero,
                zero, zero, zero, total, null, withPurchase(urls.returnUrl(), purchase.getPublicId()),
                withPurchase(urls.cancelUrl(), purchase.getPublicId()));
        GatewayPayment created = gateway.createPayment(order, "GC-CREATE-" + purchase.getPublicId());
        GiftCardPurchase saved = transactions.execute(status -> {
            GiftCardPurchase locked = purchases.findByIdForUpdate(purchase.getId()).orElseThrow();
            locked.created(created.gatewayOrderId());
            return locked;
        });
        log.info("Gift card purchase {} created: PayPal {}", saved.getPublicId(), created.gatewayOrderId());
        return view(saved, created.approveUrl(), null);
    }

    /** Called by the return page, or by the webhook. Issues the card once the money is captured. */
    public GiftCardPurchaseResponse capture(String userPublicId, String purchaseId, String paypalOrderId) {
        GiftCardPurchase purchase = transactions.execute(status -> {
            User user = userLookup.requireActiveCaller(userPublicId);
            return purchases.findByPublicId(purchaseId).filter(p -> p.getBuyerUserId().equals(user.getId()))
                    .filter(p -> paypalOrderId.equals(p.getPaypalOrderId()))
                    .orElseThrow(() -> NotFoundException.of("Gift card purchase", purchaseId));
        });
        return view(captureAndIssue(purchase.getId()), null, null);
    }

    GiftCardPurchase captureAndIssue(Long purchaseId) {
        GiftCardPurchase current = purchases.findById(purchaseId).orElseThrow();
        if (current.getStatus() != GiftCardPurchaseStatus.PENDING) {
            return current;
        }
        GatewayPayment result = gateway.capturePayment(current.getPaypalOrderId(), "GC-CAPTURE-" + current.getPublicId());
        return finish(purchaseId, result);
    }

    GiftCardPurchase finish(Long purchaseId, GatewayPayment result) {
        return transactions.execute(status -> {
            GiftCardPurchase purchase = purchases.findByIdForUpdate(purchaseId).orElseThrow();
            if (purchase.getStatus() != GiftCardPurchaseStatus.PENDING) {
                return purchase;
            }
            GatewayCapture capture = result.capture();
            if (capture != null && capture.state() == GatewayCapture.State.COMPLETED) {
                if (capture.amount().amountMinor() != purchase.getAmountMinor()) {
                    log.error("Gift card purchase {}: PayPal captured {} instead of {}. Check it by hand",
                            purchase.getPublicId(), capture.amount(), purchase.getAmountMinor());
                    purchase.failed();
                    return purchase;
                }
                Instant now = Instant.now(clock);
                purchase.paid(capture.id(), now);
                GiftCardService.Issued issued = giftCards.create(purchase.getAmountMinor(), "PURCHASE", purchase.getId(),
                        giftCards.defaultExpiry(now), purchase.recipient(), null);
                giftCards.send(issued);
                log.info("Gift card purchase {} paid; card {} issued", purchase.getPublicId(),
                        issued.card().getPublicId());
            } else if (capture != null && (capture.state() == GatewayCapture.State.DECLINED
                    || capture.state() == GatewayCapture.State.FAILED)) {
                purchase.failed();
            }
            return purchase;
        });
    }

    /** PayPal reported a refund or reversal: the card stops working if it was not used yet. */
    void refundedAtPayPal(Long purchaseId) {
        transactions.executeWithoutResult(status -> {
            GiftCardPurchase purchase = purchases.findByIdForUpdate(purchaseId).orElseThrow();
            if (purchase.getStatus() == GiftCardPurchaseStatus.REFUNDED) {
                return;
            }
            purchase.refunded(Instant.now(clock));
            cards.findByPurchaseId(purchase.getId()).ifPresent(card -> {
                if (card.getStatus() == GiftCardStatus.ACTIVE) {
                    card.disable("Payment refunded");
                } else {
                    log.warn("Gift card purchase {} was refunded but its card was already {}", purchase.getPublicId(),
                            card.getStatus());
                }
            });
        });
    }

    public PageResponse<GiftCardPurchaseResponse> mine(String userPublicId, int page, int size) {
        return transactions.execute(status -> {
            User user = userLookup.requireActiveCaller(userPublicId);
            Page<GiftCardPurchase> found = purchases.findByBuyerUserIdOrderByIdDesc(user.getId(), PageRequest.of(page, size));
            Map<Long, String> last4 = last4(found.getContent());
            return PageResponse.of(found, p -> view(p, null, last4.get(p.getId())));
        });
    }

    /** Refunds a paid purchase whose card was not used, and disables the card. */
    @PreAuthorize(Role.HAS_ADMIN)
    public GiftCardPurchaseResponse refund(String purchaseId) {
        GiftCardPurchase purchase = transactions.execute(status -> {
            GiftCardPurchase found = purchases.findByPublicId(purchaseId)
                    .orElseThrow(() -> NotFoundException.of("Gift card purchase", purchaseId));
            GiftCardPurchase locked = purchases.findByIdForUpdate(found.getId()).orElseThrow();
            if (locked.getStatus() != GiftCardPurchaseStatus.PAID) {
                throw new ConflictException(ErrorCode.CONFLICT, "Only a paid purchase can be refunded.");
            }
            GiftCard card = cards.findByPurchaseId(locked.getId()).orElseThrow();
            GiftCard lockedCard = cards.findByIdForUpdate(card.getId()).orElseThrow();
            if (lockedCard.getStatus() != GiftCardStatus.ACTIVE) {
                throw new ConflictException(ErrorCode.CONFLICT, "The card was already used or disabled; refund it by hand.");
            }
            lockedCard.disable("Refund requested by " + CurrentUser.publicId());
            return locked;
        });
        GatewayRefund refund = gateway.refund(purchase.getPaypalCaptureId(),
                Money.ofMinor(purchase.getAmountMinor(), purchase.getCurrency()), "Gift card refund",
                purchase.getPublicId(), "GC-REFUND-" + purchase.getPublicId());
        if (refund.status() == RefundStatus.FAILED || refund.status() == RefundStatus.CANCELLED) {
            log.error("Gift card purchase {}: PayPal refused the refund; its card stays disabled. Check it by hand",
                    purchase.getPublicId());
            throw new BusinessRuleException("PayPal did not accept the refund. The card is disabled; check PayPal.");
        }
        refundedAtPayPal(purchase.getId());
        log.info("Gift card purchase {} refunded by {}", purchase.getPublicId(), CurrentUser.publicId());
        return view(purchases.findById(purchase.getId()).orElseThrow(), null, null);
    }

    private Map<Long, String> last4(List<GiftCardPurchase> found) {
        return found.stream().filter(p -> p.getStatus() != GiftCardPurchaseStatus.PENDING)
                .map(p -> cards.findByPurchaseId(p.getId()).map(c -> Map.entry(p.getId(), c.getCodeLast4())))
                .flatMap(java.util.Optional::stream)
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    private static GiftCardPurchaseResponse view(GiftCardPurchase p, String approveUrl, String last4) {
        return new GiftCardPurchaseResponse(p.getPublicId(), GiftCardService.money(p.getAmountMinor()), p.getStatus(),
                p.getRecipientEmail(), p.getRecipientName(), p.getPaypalOrderId(), approveUrl, last4, p.getPaidAt(),
                p.getCreatedAt());
    }

    private static String withPurchase(String url, String purchaseId) {
        return url + (url.contains("?") ? "&" : "?") + "giftCard=" + purchaseId;
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
