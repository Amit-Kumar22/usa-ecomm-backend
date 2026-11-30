package com.biharibazaar.api.payment.service;

import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.common.web.SortWhitelist;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.repository.CustomerOrderRepository;
import com.biharibazaar.api.payment.domain.Payment;
import com.biharibazaar.api.payment.domain.Refund;
import com.biharibazaar.api.payment.dto.AdminPaymentFilter;
import com.biharibazaar.api.payment.dto.AdminPaymentResponse;
import com.biharibazaar.api.payment.repository.PaymentRepository;
import com.biharibazaar.api.payment.repository.RefundRepository;
import com.biharibazaar.api.security.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@PreAuthorize(Role.HAS_ADMIN)
public class AdminPaymentServiceImpl implements AdminPaymentService {

    private static final Set<String> SORT = Set.of("createdAt", "updatedAt", "capturedAt", "amountMinor");

    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;
    private final CustomerOrderRepository orderRepository;
    private final PaymentViews views;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminPaymentResponse> search(AdminPaymentFilter filter, Pageable pageable) {
        SortWhitelist.require(pageable.getSort(), SORT);
        Page<Payment> page = paymentRepository.findAll(specification(filter), pageable);
        Map<Long, CustomerOrder> orders = orderRepository.findAllById(page.getContent().stream()
                        .map(Payment::getOrderId).distinct().toList()).stream()
                .collect(Collectors.toMap(CustomerOrder::getId, Function.identity()));
        Map<Long, List<Refund>> refunds = page.isEmpty() ? Map.of()
                : refundRepository.findByPaymentInOrderByIdAsc(page.getContent()).stream()
                .collect(Collectors.groupingBy(refund -> refund.getPayment().getId()));
        return PageResponse.of(page, payment -> views.payment(payment, orders.get(payment.getOrderId()),
                refunds.getOrDefault(payment.getId(), List.of())));
    }

    private static Specification<Payment> specification(AdminPaymentFilter filter) {
        return Specification.allOf(
                filter.status() == null ? null : (root, q, cb) -> cb.equal(root.get("status"), filter.status()),
                filter.from() == null ? null : (root, q, cb) -> cb.greaterThanOrEqualTo(root.get("createdAt"), filter.from()),
                filter.to() == null ? null : (root, q, cb) -> cb.lessThan(root.get("createdAt"), filter.to()),
                isBlank(filter.paypalId()) ? null : (root, q, cb) -> cb.or(
                        cb.equal(root.get("paypalOrderId"), filter.paypalId().strip()),
                        cb.equal(root.get("paypalCaptureId"), filter.paypalId().strip())),
                isBlank(filter.orderNumber()) ? null : (root, q, cb) -> {
                    var ids = q.subquery(Long.class);
                    var order = ids.from(CustomerOrder.class);
                    ids.select(order.<Long>get("id")).where(cb.equal(order.get("orderNumber"),
                            filter.orderNumber().strip().toUpperCase(Locale.ROOT)));
                    return root.<Long>get("orderId").in(ids);
                });
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
