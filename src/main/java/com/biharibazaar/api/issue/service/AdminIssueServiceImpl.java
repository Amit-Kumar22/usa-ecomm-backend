package com.biharibazaar.api.issue.service;

import com.biharibazaar.api.shipping.domain.ShipmentItem;
import com.biharibazaar.api.shipping.domain.Shipment;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.catalog.service.StorefrontVariant;
import com.biharibazaar.api.catalog.service.StorefrontCatalog;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.common.outbox.OutboxPublisher;
import com.biharibazaar.api.common.tx.LockRetryTemplate;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.issue.domain.IssueStatus;
import com.biharibazaar.api.issue.domain.OrderIssue;
import com.biharibazaar.api.issue.domain.OrderIssuePhoto;
import com.biharibazaar.api.issue.dto.AdminIssueResponse;
import com.biharibazaar.api.issue.dto.IssueRefundRequest;
import com.biharibazaar.api.issue.event.IssueDecidedEvent;
import com.biharibazaar.api.issue.repository.OrderIssuePhotoRepository;
import com.biharibazaar.api.issue.repository.OrderIssueRepository;
import com.biharibazaar.api.media.storage.PrivateFileStore;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.domain.OrderItem;
import com.biharibazaar.api.order.repository.CustomerOrderRepository;
import com.biharibazaar.api.order.service.OrderPayments;
import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.shipping.service.ReshipmentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Decisions run under the order's lock, so a report is decided once and refunds cannot exceed the payment.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@PreAuthorize(Role.HAS_ADMIN)
public class AdminIssueServiceImpl implements AdminIssueService {

    private final LockRetryTemplate transactions;
    private final OrderIssueRepository issueRepository;
    private final OrderIssuePhotoRepository photoRepository;
    private final CustomerOrderRepository orderRepository;
    private final OrderPayments payments;
    private final ReshipmentService reshipments;
    private final StorefrontCatalog catalog;
    private final PrivateFileStore files;
    private final IssueViews views;
    private final OutboxPublisher outbox;
    private final Clock clock;

    @Override
    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    @Transactional(readOnly = true)
    public PageResponse<AdminIssueResponse> list(IssueStatus status, int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        Page<OrderIssue> issues = status == null ? issueRepository.findAllByOrderByIdDesc(pageable)
                : issueRepository.findByStatusOrderByIdAsc(status, pageable);
        Map<Long, CustomerOrder> orders = orderRepository.findAllById(issues.getContent().stream()
                        .map(OrderIssue::getOrderId).distinct().toList()).stream()
                .collect(Collectors.toMap(CustomerOrder::getId, Function.identity()));
        return PageResponse.of(issues, issue -> view(issue, orders.get(issue.getOrderId())));
    }

    @Override
    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    @Transactional(readOnly = true)
    public AdminIssueResponse get(String issuePublicId) {
        OrderIssue issue = require(issuePublicId);
        return view(issue, orderRepository.findById(issue.getOrderId()).orElseThrow());
    }

    @Override
    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    public PhotoFile photo(String issuePublicId, String photoPublicId) {
        OrderIssuePhoto photo = photoRepository.findByPublicIdAndIssueId(photoPublicId, require(issuePublicId).getId())
                .orElseThrow(() -> NotFoundException.of("Photo", photoPublicId));
        return new PhotoFile(photo.getContentType(), files.read(photo.getFileKey()));
    }

    @Override
    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    public AdminIssueResponse refund(String staffId, String issuePublicId, IssueRefundRequest request) {
        AtomicReference<Long> refundId = new AtomicReference<>();
        AdminIssueResponse response = decide(issuePublicId, (order, issue) -> {
            refundId.set(payments.requestRefund(order, Money.ofMajor(request.amount(), order.getCurrency()),
                    "issue:" + issue.getPublicId(), "Refund for a reported problem", staffId));
            issue.approveRefund(refundId.get(), staffId, request.note().strip(), Instant.now(clock));
        });
        payments.sendRefunds(List.of(refundId.get()));
        return response;
    }

    @Override
    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    public AdminIssueResponse reship(String staffId, String issuePublicId, String note) {
        return decide(issuePublicId, (order, issue) -> {
            Map<OrderItem, Integer> quantities = new LinkedHashMap<>();
            issue.getItems().forEach(item -> quantities.put(item.getOrderItem(), item.getQuantity()));
            issue.approveReship(reshipments.create(order, quantities), staffId, note.strip(), Instant.now(clock));
        });
    }

    @Override
    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    public AdminIssueResponse exchange(String staffId, String issuePublicId, String note) {
        return decide(issuePublicId, (order, issue) -> {
            issue.requireExchange();
            List<Shipment.ReshipLine> lines = issue.getItems().stream().map(item -> {
                StorefrontVariant wanted = catalog.variantByPublicId(item.getExchangeVariantPublicId())
                        .filter(StorefrontVariant::purchasable)
                        .orElseThrow(() -> new ConflictException(ErrorCode.ISSUE_NOT_ALLOWED, "Size "
                                + item.getExchangeVariantName() + " (" + item.getExchangeSku() + ") is no longer sold. "
                                + "Refund or reject the report instead."));
                return new Shipment.ReshipLine(item.getOrderItem(), item.getQuantity(), new ShipmentItem.Exchange(
                        wanted.id(), wanted.sku(), wanted.variantName(), wanted.netWeightG()));
            }).toList();
            issue.approveExchange(reshipments.create(order, lines), staffId, note.strip(), Instant.now(clock));
        });
    }

    @Override
    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    public AdminIssueResponse reject(String staffId, String issuePublicId, String note) {
        return decide(issuePublicId, (order, issue) -> issue.reject(staffId, note.strip(), Instant.now(clock)));
    }

    private AdminIssueResponse decide(String issuePublicId, BiConsumer<CustomerOrder, OrderIssue> decision) {
        return transactions.execute(() -> {
            CustomerOrder order = issueRepository.findOrderId(issuePublicId).flatMap(orderRepository::findByIdForUpdate)
                    .orElseThrow(() -> NotFoundException.of("Issue", issuePublicId));
            OrderIssue issue = require(issuePublicId);
            issue.requireOpen();
            decision.accept(order, issue);
            outbox.publish(order.getPublicId(), new IssueDecidedEvent(issue.getPublicId(), order.getPublicId(),
                    order.getOrderNumber(), issue.getStatus().name(), issue.getResolutionNote()));
            log.info("Issue {} of order {} decided: {}", issuePublicId, order.getOrderNumber(), issue.getStatus());
            return view(issue, order);
        });
    }

    private OrderIssue require(String issuePublicId) {
        return issueRepository.findByPublicId(issuePublicId)
                .orElseThrow(() -> NotFoundException.of("Issue", issuePublicId));
    }

    private AdminIssueResponse view(OrderIssue issue, CustomerOrder order) {
        return new AdminIssueResponse(views.issue(issue), order.getPublicId(), order.getOrderNumber(), issue.getDecidedBy());
    }
}
