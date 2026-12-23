package com.biharibazaar.api.returns.service;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.catalog.service.StorefrontCatalog;
import com.biharibazaar.api.catalog.service.StorefrontVariant;
import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.issue.service.PhotoFile;
import com.biharibazaar.api.media.domain.MediaContentType;
import com.biharibazaar.api.media.storage.PrivateFileStore;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.domain.OrderItem;
import com.biharibazaar.api.order.domain.OrderStatus;
import com.biharibazaar.api.order.repository.CustomerOrderRepository;
import com.biharibazaar.api.order.service.OrderPayments;
import com.biharibazaar.api.returns.domain.RefundMethod;
import com.biharibazaar.api.returns.domain.ReturnRequest;
import com.biharibazaar.api.returns.domain.ReturnRequestItem;
import com.biharibazaar.api.returns.domain.ReturnSettings;
import com.biharibazaar.api.returns.domain.ReturnStatus;
import com.biharibazaar.api.returns.dto.CreateReturnRequest;
import com.biharibazaar.api.returns.dto.ReturnEligibilityResponse;
import com.biharibazaar.api.returns.dto.ReturnRefundRequest;
import com.biharibazaar.api.returns.dto.ReturnResponse;
import com.biharibazaar.api.returns.dto.ReturnSettingsRequest;
import com.biharibazaar.api.returns.dto.ReturnSettingsResponse;
import com.biharibazaar.api.returns.repository.ReturnRequestRepository;
import com.biharibazaar.api.returns.repository.ReturnSettingsRepository;
import com.biharibazaar.api.rewards.domain.RewardKind;
import com.biharibazaar.api.rewards.domain.RewardReason;
import com.biharibazaar.api.rewards.service.WalletService;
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
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Returns: eligibility, requests, and the staff steps up to the refund.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReturnService {

    private static final int MAX_LABEL_BYTES = 5 * 1024 * 1024;
    private static final byte[] PDF_MAGIC = "%PDF-".getBytes();

    private final ReturnRequestRepository returns;
    private final ReturnSettingsRepository settingsRepository;
    private final CustomerOrderRepository orders;
    private final StorefrontCatalog catalog;
    private final OrderPayments payments;
    private final WalletService wallet;
    private final PrivateFileStore files;
    private final UserLookup userLookup;
    private final ReturnNotifier notifier;
    private final TransactionTemplate transactions;
    private final Clock clock;

    // ------------------------------------------------------------------ settings

    public ReturnSettingsResponse settings() {
        return transactions.execute(status -> settingsView(currentSettings()));
    }

    @PreAuthorize(Role.HAS_ADMIN)
    public ReturnSettingsResponse updateSettings(ReturnSettingsRequest r) {
        return transactions.execute(status -> {
            ReturnSettings s = currentSettings();
            s.update(new ReturnSettings.Values(r.enabled(), r.windowDays(), r.apparelReturnable(), r.foodReturnable(),
                    r.customerPaysReturnShipping(), minor(r.returnShippingFee()), r.restockingFeePercent(),
                    r.storeCreditAllowed(), r.instructions() == null || r.instructions().isBlank() ? null
                    : r.instructions().strip()), CurrentUser.publicId(), Instant.now(clock));
            log.info("Return settings changed by {}", CurrentUser.publicId());
            return settingsView(s);
        });
    }

    // ------------------------------------------------------------------ customer

    public ReturnEligibilityResponse eligibility(String userPublicId, String orderPublicId) {
        return transactions.execute(status -> {
            User user = userLookup.requireActiveCaller(userPublicId);
            CustomerOrder order = ownOrder(user, orderPublicId);
            ReturnSettings s = currentSettings();
            Optional<String> blocked = blocked(order, s);
            Map<Long, Integer> left = returnable(order, s);
            List<ReturnEligibilityResponse.Item> items = order.getItems().stream().map(i ->
                    new ReturnEligibilityResponse.Item(i.getPublicId(), i.getProductName(), i.getVariantName(),
                            left.getOrDefault(i.getId(), 0) > 0, left.getOrDefault(i.getId(), 0))).toList();
            boolean any = items.stream().anyMatch(ReturnEligibilityResponse.Item::returnable);
            String reason = blocked.orElse(any ? null : "None of these items can be returned.");
            return new ReturnEligibilityResponse(reason == null, reason, deadline(order, s), items, settingsView(s));
        });
    }

    public ReturnResponse create(String userPublicId, CreateReturnRequest r) {
        ReturnResponse created = transactions.execute(status -> {
            User user = userLookup.requireActiveCaller(userPublicId);
            CustomerOrder order = orders.findByIdForUpdate(ownOrder(user, r.orderId()).getId()).orElseThrow();
            ReturnSettings s = currentSettings();
            blocked(order, s).ifPresent(reason -> {
                throw new BusinessRuleException(reason);
            });
            RefundMethod method = r.refundMethod() == null ? RefundMethod.ORIGINAL : r.refundMethod();
            if (method == RefundMethod.STORE_CREDIT && !s.isStoreCreditAllowed()) {
                throw ValidationException.ofField("refundMethod", "store credit is not offered", "Return");
            }
            Map<String, OrderItem> byPublicId = order.getItems().stream()
                    .collect(Collectors.toMap(OrderItem::getPublicId, Function.identity()));
            Map<Long, Integer> left = returnable(order, s);
            Map<Long, Integer> quantities = new LinkedHashMap<>();
            for (CreateReturnRequest.Line line : r.items()) {
                OrderItem item = byPublicId.get(line.itemId());
                if (item == null) {
                    throw ValidationException.ofField("items", "unknown item " + line.itemId(), "Return");
                }
                int total = quantities.merge(item.getId(), line.quantity(), Integer::sum);
                if (total > left.getOrDefault(item.getId(), 0)) {
                    throw ValidationException.ofField("items", item.getProductName() + " cannot be returned in that "
                            + "quantity", "Return");
                }
            }
            ReturnRequest saved = returns.saveAndFlush(new ReturnRequest(order.getId(), user.getId(), r.reason(),
                    r.comment() == null || r.comment().isBlank() ? null : r.comment().strip(), method,
                    order.getCurrency(), quantities, fees(order, quantities, s)));
            log.info("Return {} asked for order {}", saved.getPublicId(), order.getOrderNumber());
            return view(saved, order, false);
        });
        notifier.requested(created);
        return created;
    }

    public PageResponse<ReturnResponse> mine(String userPublicId, int page, int size) {
        return transactions.execute(status -> {
            User user = userLookup.requireActiveCaller(userPublicId);
            return views(returns.findByUserIdOrderByIdDesc(user.getId(), PageRequest.of(page, size)), false);
        });
    }

    public ReturnResponse myReturn(String userPublicId, String returnId) {
        return transactions.execute(status -> {
            ReturnRequest found = own(userPublicId, returnId);
            return view(found, orders.findById(found.getOrderId()).orElseThrow(), false);
        });
    }

    public ReturnResponse cancel(String userPublicId, String returnId) {
        return transactions.execute(status -> {
            ReturnRequest found = returns.findByIdForUpdate(own(userPublicId, returnId).getId()).orElseThrow();
            found.cancel();
            return view(found, orders.findById(found.getOrderId()).orElseThrow(), false);
        });
    }

    public ReturnResponse shipped(String userPublicId, String returnId, String carrier, String tracking) {
        return transactions.execute(status -> {
            ReturnRequest found = returns.findByIdForUpdate(own(userPublicId, returnId).getId()).orElseThrow();
            found.shippedBack(blank(carrier), blank(tracking), Instant.now(clock));
            return view(found, orders.findById(found.getOrderId()).orElseThrow(), false);
        });
    }

    public PhotoFile myLabel(String userPublicId, String returnId) {
        return label(own(userPublicId, returnId));
    }

    // ------------------------------------------------------------------ staff

    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    public PageResponse<ReturnResponse> list(ReturnStatus status, int page, int size) {
        return transactions.execute(tx -> views(status == null
                ? returns.findAllByOrderByIdDesc(PageRequest.of(page, size))
                : returns.findByStatusOrderByIdDesc(status, PageRequest.of(page, size)), true));
    }

    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    public ReturnResponse get(String returnId) {
        return transactions.execute(status -> {
            ReturnRequest found = require(returnId);
            return view(found, orders.findById(found.getOrderId()).orElseThrow(), true);
        });
    }

    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    public ReturnResponse approve(String returnId, String note) {
        ReturnResponse result = change(returnId, r -> r.approve(CurrentUser.publicId(), blank(note), Instant.now(clock)));
        notifier.decided(result);
        return result;
    }

    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    public ReturnResponse reject(String returnId, String note) {
        ReturnResponse result = change(returnId, r -> r.reject(CurrentUser.publicId(), blank(note)));
        notifier.decided(result);
        return result;
    }

    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    public ReturnResponse addLabel(String returnId, MultipartFile file, String carrier, String tracking) {
        String key = null;
        String type = null;
        if (file != null && !file.isEmpty()) {
            byte[] content = read(file);
            type = labelType(content);
            key = files.save(content);
        }
        String newKey = key;
        String newType = type;
        List<String> toDelete = new ArrayList<>();
        try {
            ReturnResponse result = change(returnId, r -> {
                String old = r.label(newKey, newType, blank(carrier), blank(tracking));
                if (old != null) {
                    toDelete.add(old);
                }
            });
            toDelete.forEach(this::deleteQuietly);
            notifier.labelReady(result);
            return result;
        } catch (RuntimeException ex) {
            if (newKey != null) {
                deleteQuietly(newKey);
            }
            throw ex;
        }
    }

    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    public PhotoFile staffLabel(String returnId) {
        return label(require(returnId));
    }

    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    public ReturnResponse receive(String returnId, String note) {
        return change(returnId, r -> r.received(CurrentUser.publicId(), blank(note), Instant.now(clock)));
    }

    /** Refunds a received return to PayPal or store credit. */
    @PreAuthorize(Role.HAS_ADMIN)
    public ReturnResponse refund(String returnId, ReturnRefundRequest request) {
        List<Long> refundIds = new ArrayList<>();
        ReturnResponse result = transactions.execute(status -> {
            ReturnRequest found = require(returnId);
            CustomerOrder order = orders.findByIdForUpdate(found.getOrderId()).orElseThrow();
            ReturnRequest locked = returns.findByIdForUpdate(found.getId()).orElseThrow();
            if (locked.getStatus() != ReturnStatus.RECEIVED) {
                throw new ConflictException(ErrorCode.CONFLICT, "Receive the items before refunding.");
            }
            long amount = request.amount() == null ? locked.expectedRefundMinor() : minor(request.amount());
            if (amount <= 0) {
                throw ValidationException.ofField("amount", "nothing to refund; send an amount", "Return");
            }
            Long refundId = null;
            if (locked.getRefundMethod() == RefundMethod.STORE_CREDIT) {
                wallet.post(locked.getUserId(), RewardKind.STORE_CREDIT, RewardReason.RETURN_REFUND, amount, order.getId(),
                        "RETURN:" + locked.getId(), "Return " + order.getOrderNumber(), CurrentUser.publicId());
            } else {
                refundId = payments.requestRefund(order, Money.ofMinor(amount, order.getCurrency()),
                        "return:" + locked.getPublicId(), "Refund for returned items", CurrentUser.publicId());
                refundIds.add(refundId);
            }
            locked.refunded(amount, refundId, CurrentUser.publicId(), blank(request.note()), Instant.now(clock));
            log.info("Return {} of order {} refunded: {} to {}", locked.getPublicId(), order.getOrderNumber(),
                    Money.ofMinor(amount, order.getCurrency()), locked.getRefundMethod());
            return view(locked, order, true);
        });
        if (!refundIds.isEmpty()) {
            payments.sendRefunds(refundIds);
        }
        notifier.refunded(result);
        return result;
    }

    // ------------------------------------------------------------------ helpers

    private ReturnResponse change(String returnId, java.util.function.Consumer<ReturnRequest> step) {
        return transactions.execute(status -> {
            ReturnRequest locked = returns.findByIdForUpdate(require(returnId).getId()).orElseThrow();
            step.accept(locked);
            log.info("Return {} is now {} ({})", locked.getPublicId(), locked.getStatus(), CurrentUser.publicId());
            return view(locked, orders.findById(locked.getOrderId()).orElseThrow(), true);
        });
    }

    private ReturnSettings currentSettings() {
        return settingsRepository.findById(ReturnSettings.ID)
                .orElseThrow(() -> new IllegalStateException("return_settings row is missing"));
    }

    private CustomerOrder ownOrder(User user, String orderPublicId) {
        return orders.findByPublicIdAndUserId(orderPublicId, user.getId())
                .orElseThrow(() -> NotFoundException.of("Order", orderPublicId));
    }

    private ReturnRequest own(String userPublicId, String returnId) {
        User user = userLookup.requireActiveCaller(userPublicId);
        return returns.findByPublicIdAndUserId(returnId, user.getId())
                .orElseThrow(() -> NotFoundException.of("Return", returnId));
    }

    private ReturnRequest require(String returnId) {
        return returns.findByPublicId(returnId).orElseThrow(() -> NotFoundException.of("Return", returnId));
    }

    private Instant deadline(CustomerOrder order, ReturnSettings s) {
        return order.getDeliveredAt() == null ? null : order.getDeliveredAt().plus(Duration.ofDays(s.getWindowDays()));
    }

    private Optional<String> blocked(CustomerOrder order, ReturnSettings s) {
        if (!s.isEnabled()) {
            return Optional.of("Returns are not offered right now. Contact us if there is a problem with your order.");
        }
        if (order.getStatus() != OrderStatus.DELIVERED || order.getDeliveredAt() == null) {
            return Optional.of("Items can be returned once the order is delivered.");
        }
        if (Instant.now(clock).isAfter(deadline(order, s))) {
            return Optional.of("The return window for this order has closed.");
        }
        return Optional.empty();
    }

    /** Units of each order item that can still be returned. */
    private Map<Long, Integer> returnable(CustomerOrder order, ReturnSettings s) {
        Map<Long, Integer> taken = new HashMap<>();
        returns.findByOrderId(order.getId()).stream()
                .filter(r -> r.getStatus() != ReturnStatus.REJECTED && r.getStatus() != ReturnStatus.CANCELLED)
                .flatMap(r -> r.getItems().stream())
                .forEach(i -> taken.merge(i.getOrderItemId(), i.getQuantity(), Integer::sum));
        Map<Long, StorefrontVariant> variants = catalog.variantsByIds(order.getItems().stream()
                .map(OrderItem::getVariantId).distinct().toList());
        Map<Long, Integer> left = new HashMap<>();
        for (OrderItem item : order.getItems()) {
            StorefrontVariant variant = variants.get(item.getVariantId());
            boolean apparel = variant != null ? variant.apparel() : item.getMaterial() != null;
            boolean allowed = apparel ? s.isApparelReturnable() : s.isFoodReturnable();
            left.put(item.getId(), allowed ? Math.max(0, item.getQuantity() - taken.getOrDefault(item.getId(), 0)) : 0);
        }
        return left;
    }

    private ReturnRequest.Fees fees(CustomerOrder order, Map<Long, Integer> quantities, ReturnSettings s) {
        long goods = 0;
        long goodsAll = order.getItems().stream().mapToLong(OrderItem::getNetAmountMinor).sum();
        for (OrderItem item : order.getItems()) {
            Integer quantity = quantities.get(item.getId());
            if (quantity != null) {
                goods += item.getNetAmountMinor() * quantity / item.getQuantity();
            }
        }
        long tax = goodsAll == 0 ? 0 : order.getSalesTaxMinor() * goods / goodsAll;
        long value = goods + tax;
        long restocking = s.getRestockingFeePercent().multiply(BigDecimal.valueOf(goods))
                .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP).longValue();
        long shipping = s.isCustomerPaysReturnShipping() ? s.getReturnShippingFeeMinor() : 0;
        return new ReturnRequest.Fees(value, restocking, shipping);
    }

    private PageResponse<ReturnResponse> views(Page<ReturnRequest> page, boolean staff) {
        Map<Long, CustomerOrder> byId = orders.findAllById(page.getContent().stream().map(ReturnRequest::getOrderId)
                .distinct().toList()).stream().collect(Collectors.toMap(CustomerOrder::getId, Function.identity()));
        return PageResponse.of(page, r -> view(r, byId.get(r.getOrderId()), staff));
    }

    private ReturnResponse view(ReturnRequest r, CustomerOrder order, boolean staff) {
        Map<Long, OrderItem> items = order.getItems().stream().collect(Collectors.toMap(OrderItem::getId, Function.identity()));
        List<ReturnResponse.Item> lines = r.getItems().stream().map((ReturnRequestItem i) -> {
            OrderItem item = items.get(i.getOrderItemId());
            return new ReturnResponse.Item(item.getPublicId(), item.getSku(), item.getProductName(), item.getVariantName(),
                    i.getQuantity());
        }).toList();
        return new ReturnResponse(r.getPublicId(), order.getPublicId(), order.getOrderNumber(), r.getStatus(), r.getReason(),
                r.getComment(), r.getRefundMethod(), lines, money(r.getItemsValueMinor(), r.getCurrency()),
                money(r.getRestockingFeeMinor(), r.getCurrency()), money(r.getShippingFeeMinor(), r.getCurrency()),
                money(r.expectedRefundMinor(), r.getCurrency()),
                r.getRefundAmountMinor() == null ? null : money(r.getRefundAmountMinor(), r.getCurrency()),
                r.getStaffNote(), r.getLabelFileKey() != null, r.getReturnCarrier(), r.getReturnTracking(), r.getCreatedAt(),
                r.getApprovedAt(), r.getCustomerShippedAt(), r.getReceivedAt(), r.getRefundedAt(),
                staff ? r.getDecidedBy() : null);
    }

    private ReturnSettingsResponse settingsView(ReturnSettings s) {
        return new ReturnSettingsResponse(s.isEnabled(), s.getWindowDays(), s.isApparelReturnable(), s.isFoodReturnable(),
                s.isCustomerPaysReturnShipping(), money(s.getReturnShippingFeeMinor(), "USD"), s.getRestockingFeePercent(),
                s.isStoreCreditAllowed(), s.getInstructions());
    }

    private PhotoFile label(ReturnRequest r) {
        if (r.getLabelFileKey() == null) {
            throw NotFoundException.of("Return label", r.getPublicId());
        }
        return new PhotoFile(r.getLabelContentType(), files.read(r.getLabelFileKey()));
    }

    private static String labelType(byte[] content) {
        if (content.length >= PDF_MAGIC.length && Arrays.equals(Arrays.copyOf(content, PDF_MAGIC.length), PDF_MAGIC)) {
            return "application/pdf";
        }
        return MediaContentType.detect(content).map(MediaContentType::mimeType).orElseThrow(() ->
                ValidationException.ofField("file", "must be a PDF, JPEG, PNG or WebP file", "ContentType"));
    }

    private static byte[] read(MultipartFile file) {
        if (file.getSize() > MAX_LABEL_BYTES) {
            throw ValidationException.ofField("file", "must be 5 MB or smaller", "Size");
        }
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw ValidationException.ofField("file", "could not be read", "File");
        }
    }

    private void deleteQuietly(String key) {
        try {
            files.delete(key);
        } catch (RuntimeException ex) {
            log.warn("Could not delete return label file: {}", ex.getMessage());
        }
    }

    private static long minor(BigDecimal amount) {
        return amount.movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).longValueExact();
    }

    private static MoneyResponse money(long minor, String currency) {
        return MoneyResponse.of(Money.ofMinor(minor, currency));
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
