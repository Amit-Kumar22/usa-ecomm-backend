package com.biharibazaar.api.order.service;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.common.csv.CsvSafety;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.common.tx.LockRetryTemplate;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.common.web.SortWhitelist;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.domain.OrderActor;
import com.biharibazaar.api.order.domain.OrderItem;
import com.biharibazaar.api.order.domain.OrderNote;
import com.biharibazaar.api.order.domain.OrderStateMachine;
import com.biharibazaar.api.order.domain.OrderStatus;
import com.biharibazaar.api.order.domain.ShippingAddress;
import com.biharibazaar.api.order.dto.AdminOrderFilter;
import com.biharibazaar.api.order.dto.AdminOrderResponse;
import com.biharibazaar.api.order.dto.AdminOrderSummaryResponse;
import com.biharibazaar.api.order.dto.StatusOverrideRequest;
import com.biharibazaar.api.order.repository.CustomerOrderRepository;
import com.biharibazaar.api.order.repository.OrderNoteRepository;
import com.biharibazaar.api.order.repository.OrderStatusChangeRepository;
import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.repository.UserRepository;
import com.biharibazaar.api.user.repository.UserSpecifications;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

@Slf4j
@Service
@RequiredArgsConstructor
@PreAuthorize(Role.HAS_ADMIN)
public class AdminOrderServiceImpl implements AdminOrderService {

    private static final Set<String> SORT = Set.of("createdAt", "updatedAt", "totalMinor", "orderNumber");
    private static final Set<OrderStatus> HOLDABLE =
            EnumSet.of(OrderStatus.PAID, OrderStatus.PROCESSING, OrderStatus.PACKED);
    private static final int EXPORT_LIMIT = 10_000;
    private static final int EXPORT_PAGE = 500;
    private static final String[] EXPORT_COLUMNS = {"order_number", "placed_at_utc", "status", "payment_status",
            "customer_name", "customer_email", "ship_city", "ship_state", "ship_zip", "ship_country", "units", "currency",
            "items_subtotal", "item_discount", "combo_discount", "coupon_discount", "shipping", "packaging", "import_duties", "customs_fees",
            "sales_tax", "total", "paid_at_utc", "shipped_at_utc", "delivered_at_utc"};

    private final LockRetryTemplate transactions;
    private final CustomerOrderRepository orderRepository;
    private final OrderStatusChangeRepository historyRepository;
    private final OrderNoteRepository noteRepository;
    private final UserRepository userRepository;
    private final OrderStateMachine stateMachine;
    private final OrderShipments shipments;
    private final OrderViews views;

    @Override
    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    @Transactional(readOnly = true)
    public PageResponse<AdminOrderSummaryResponse> search(AdminOrderFilter filter, Pageable pageable) {
        SortWhitelist.require(pageable.getSort(), SORT);
        Page<CustomerOrder> page = orderRepository.findAll(specification(filter), pageable);
        Map<Long, User> users = users(page.getContent());
        return PageResponse.of(page, order -> {
            User user = users.get(order.getUserId());
            return new AdminOrderSummaryResponse(order.getPublicId(), order.getOrderNumber(), order.getStatus(),
                    order.getPaymentStatus(), order.getReviewReason(), user.getPublicId(), user.getFullName(),
                    user.getEmail(), order.getShippingAddress().getStateCode(), MoneyResponse.of(order.total()),
                    order.getCreatedAt());
        });
    }

    @Override
    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    @Transactional(readOnly = true)
    public AdminOrderResponse get(String orderPublicId) {
        return view(orderRepository.findByPublicId(orderPublicId)
                .orElseThrow(() -> NotFoundException.of("Order", orderPublicId)));
    }

    @Override
    public AdminOrderResponse hold(String staffId, String orderPublicId, String reason) {
        return locked(orderPublicId, order -> {
            if (!HOLDABLE.contains(order.getStatus())) {
                throw new ConflictException(ErrorCode.INVALID_ORDER_TRANSITION,
                        "Only PAID, PROCESSING and PACKED orders can be put on hold; this one is " + order.getStatus() + ".");
            }
            stateMachine.transition(order, OrderStatus.ON_HOLD, OrderActor.staff(staffId), reason.strip());
        });
    }

    @Override
    public AdminOrderResponse resume(String staffId, String orderPublicId, String reason) {
        return locked(orderPublicId, order -> stateMachine.resume(order, OrderActor.staff(staffId), reason.strip()));
    }

    @Override
    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    public AdminOrderResponse addNote(String staffId, String orderPublicId, String note) {
        return locked(orderPublicId, order -> noteRepository.save(new OrderNote(order.getId(), staffId, note.strip())));
    }

    @Override
    @PreAuthorize(Role.HAS_SUPER_ADMIN)
    public AdminOrderResponse override(String staffId, String orderPublicId, StatusOverrideRequest request) {
        return locked(orderPublicId, order -> {
            OrderStatus from = order.getStatus();
            stateMachine.override(order, request.status(), OrderActor.staff(staffId), request.reason().strip());
            log.warn("Status of order {} was forced from {} to {} by {}", order.getOrderNumber(), from, request.status(),
                    staffId);
        });
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportCsv(AdminOrderFilter filter) {
        Specification<CustomerOrder> matching = specification(filter);
        if (orderRepository.count(matching) > EXPORT_LIMIT) {
            throw ValidationException.ofField("from", "narrow the filter: at most " + EXPORT_LIMIT
                    + " orders can be exported at once", "Max");
        }
        StringWriter out = new StringWriter();
        out.write('﻿');
        try (CSVPrinter printer = new CSVPrinter(out, CSVFormat.DEFAULT.builder().setHeader(EXPORT_COLUMNS).get())) {
            List<CustomerOrder> orders;
            long afterId = 0;
            do {
                long after = afterId;
                orders = orderRepository.findBy(matching.and((root, q, cb) -> cb.greaterThan(root.get("id"), after)),
                        query -> query.sortBy(Sort.by("id")).limit(EXPORT_PAGE).all());
                Map<Long, User> users = users(orders);
                for (CustomerOrder order : orders) {
                    printer.printRecord(row(order, users.get(order.getUserId())));
                    afterId = order.getId();
                }
            } while (orders.size() == EXPORT_PAGE);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static List<Object> row(CustomerOrder o, User user) {
        ShippingAddress to = o.getShippingAddress();
        List<Object> row = new ArrayList<>(List.of(o.getOrderNumber(), o.getCreatedAt(), o.getStatus(), o.getPaymentStatus(),
                CsvSafety.neutralize(user.getFullName()), CsvSafety.neutralize(user.getEmail()),
                CsvSafety.neutralize(to.getCity()), to.getStateCode(), to.getZip(), to.getCountryCode(),
                o.getItems().stream().mapToInt(OrderItem::getQuantity).sum(), o.getCurrency()));
        LongStream.of(o.getItemsSubtotalMinor(), o.getItemDiscountMinor(), o.getComboDiscountMinor(),
                        o.getCouponDiscountMinor(),
                        o.getShippingFeeMinor(), o.getPackagingFeeMinor(), o.getImportDutiesMinor(), o.getCustomsFeesMinor(),
                        o.getSalesTaxMinor(), o.getTotalMinor())
                .forEach(minor -> row.add(o.money(minor).toMajor().toPlainString()));
        row.add(o.getPaidAt());
        row.add(o.getShippedAt());
        row.add(o.getDeliveredAt());
        return row;
    }

    private AdminOrderResponse locked(String orderPublicId, Consumer<CustomerOrder> work) {
        return transactions.execute(() -> {
            CustomerOrder order = orderRepository.findIdByPublicId(orderPublicId)
                    .flatMap(orderRepository::findByIdForUpdate)
                    .orElseThrow(() -> NotFoundException.of("Order", orderPublicId));
            work.accept(order);
            return view(order);
        });
    }

    private AdminOrderResponse view(CustomerOrder o) {
        User user = userRepository.findById(o.getUserId()).orElseThrow();
        return new AdminOrderResponse(views.order(o), user.getPublicId(), user.getFullName(), user.getEmail(),
                o.getHeldFrom(), o.getReviewReason(), o.getReviewFlaggedAt(), o.getPaidAt(), o.getShippedAt(),
                o.getDeliveredAt(), o.getCancelledAt(), o.getCancelReason(),
                historyRepository.findByOrderIdOrderByIdAsc(o.getId()).stream()
                        .map(c -> new AdminOrderResponse.HistoryEntry(c.getFromStatus(), c.getToStatus(), c.getActorType(),
                                c.getActorId(), c.getNote(), c.isOverride(), c.getOccurredAt()))
                        .toList(),
                noteRepository.findByOrderIdOrderByIdAsc(o.getId()).stream()
                        .map(n -> new AdminOrderResponse.Note(n.getPublicId(), n.getNote(), n.getAuthorId(), n.getCreatedAt()))
                        .toList(),
                shipments.forOrder(o.getId()));
    }

    private Map<Long, User> users(List<CustomerOrder> orders) {
        return userRepository.findAllById(orders.stream().map(CustomerOrder::getUserId).distinct().toList()).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
    }

    private static Specification<CustomerOrder> specification(AdminOrderFilter filter) {
        return Specification.allOf(
                filter.status() == null ? null : (root, q, cb) -> cb.equal(root.get("status"), filter.status()),
                filter.paymentStatus() == null ? null
                        : (root, q, cb) -> cb.equal(root.get("paymentStatus"), filter.paymentStatus()),
                filter.from() == null ? null : (root, q, cb) -> cb.greaterThanOrEqualTo(root.get("createdAt"), filter.from()),
                filter.to() == null ? null : (root, q, cb) -> cb.lessThan(root.get("createdAt"), filter.to()),
                filter.country() == null ? null
                        : (root, q, cb) -> cb.equal(root.get("shippingAddress").get("countryCode"), filter.country()),
                filter.state() == null ? null
                        : (root, q, cb) -> cb.equal(root.get("shippingAddress").get("stateCode"), filter.state()),
                filter.flagged() == null ? null : (root, q, cb) -> filter.flagged()
                        ? cb.isNotNull(root.get("reviewReason")) : cb.isNull(root.get("reviewReason")),
                isBlank(filter.orderNumber()) ? null : (root, q, cb) -> cb.equal(root.get("orderNumber"),
                        filter.orderNumber().strip().toUpperCase(Locale.ROOT)),
                isBlank(filter.customer()) ? null : (root, q, cb) -> {
                    var ids = q.subquery(Long.class);
                    var user = ids.from(User.class);
                    ids.select(user.<Long>get("id")).where(
                            UserSpecifications.matchesText(filter.customer()).toPredicate(user, null, cb));
                    return root.<Long>get("userId").in(ids);
                });
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
