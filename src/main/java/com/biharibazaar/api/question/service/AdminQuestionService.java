package com.biharibazaar.api.question.service;

import com.biharibazaar.api.catalog.domain.Product;
import com.biharibazaar.api.catalog.repository.ProductRepository;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.notification.NotificationService;
import com.biharibazaar.api.question.domain.ProductQuestion;
import com.biharibazaar.api.question.domain.QuestionStatus;
import com.biharibazaar.api.question.dto.AdminQuestionResponse;
import com.biharibazaar.api.question.dto.AnswerQuestionRequest;
import com.biharibazaar.api.question.dto.RejectQuestionRequest;
import com.biharibazaar.api.question.repository.ProductQuestionRepository;
import com.biharibazaar.api.security.CurrentUser;
import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.repository.UserRepository;
import com.biharibazaar.api.user.service.UserRecipients;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Staff answer or reject product questions. Answered questions become public.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
public class AdminQuestionService {

    private final ProductQuestionRepository questions;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final UserRecipients userRecipients;
    private final NotificationService notificationService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PageResponse<AdminQuestionResponse> list(QuestionStatus status, String productId, int page, int size) {
        Specification<ProductQuestion> spec = (root, query, cb) -> cb.isNull(root.get("deletedAt"));
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (productId != null && !productId.isBlank()) {
            Long id = productRepository.findByPublicIdAndDeletedAtIsNull(productId.strip()).map(Product::getId).orElse(-1L);
            spec = spec.and((root, query, cb) -> cb.equal(root.get("productId"), id));
        }
        Sort sort = status == QuestionStatus.PENDING
                ? Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("id"))
                : Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
        Page<ProductQuestion> found = questions.findAll(spec, PageRequest.of(page, size, sort));
        Views views = views(found.getContent());
        return PageResponse.of(found, views::view);
    }

    @Transactional(readOnly = true)
    public AdminQuestionResponse get(String questionId) {
        ProductQuestion question = require(questionId);
        return views(List.of(question)).view(question);
    }

    @Transactional
    public AdminQuestionResponse answer(String questionId, AnswerQuestionRequest request) {
        ProductQuestion question = require(questionId);
        Instant now = Instant.now(clock);
        boolean first = question.answer(request.answer().strip(), CurrentUser.publicId(), now);
        Product product = productRepository.findById(question.getProductId()).orElseThrow();
        if (first && question.getUserId() != null) {
            userRecipients.forUser(question.getUserId()).ifPresent(recipient -> notificationService.sendQuestionAnswered(
                    recipient, new NotificationService.QuestionAnswered(question.getPublicId(), product.getPublicId(),
                            product.getSlug(), product.getName(), now)));
        }
        log.info("Question {} answered by {}", question.getPublicId(), CurrentUser.publicId());
        return views(List.of(question)).view(question);
    }

    @Transactional
    public AdminQuestionResponse reject(String questionId, RejectQuestionRequest request) {
        ProductQuestion question = require(questionId);
        question.reject(request.reason().strip(), CurrentUser.publicId(), Instant.now(clock));
        log.info("Question {} rejected by {}", question.getPublicId(), CurrentUser.publicId());
        return views(List.of(question)).view(question);
    }

    @Transactional
    public void delete(String questionId) {
        require(questionId).delete(Instant.now(clock));
    }

    private ProductQuestion require(String questionId) {
        return questions.findByPublicIdAndDeletedAtIsNull(questionId)
                .orElseThrow(() -> NotFoundException.of("Question", questionId));
    }

    private Views views(Collection<ProductQuestion> found) {
        Map<Long, Product> products = productRepository.findAllById(found.stream().map(ProductQuestion::getProductId)
                .distinct().toList()).stream().collect(Collectors.toMap(Product::getId, Function.identity()));
        Map<Long, User> users = userRepository.findAllById(found.stream().map(ProductQuestion::getUserId)
                        .filter(Objects::nonNull).distinct().toList()).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        return new Views(products, users);
    }

    private record Views(Map<Long, Product> products, Map<Long, User> users) {

        AdminQuestionResponse view(ProductQuestion q) {
            Product product = products.get(q.getProductId());
            User user = q.getUserId() == null ? null : users.get(q.getUserId());
            return new AdminQuestionResponse(q.getPublicId(), product == null ? null : product.getPublicId(),
                    product == null ? null : product.getSlug(), product == null ? null : product.getName(),
                    q.getQuestion(), q.getAuthorName(), user == null ? null : user.getEmail(), q.getStatus(),
                    q.getAnswer(), q.getRejectionReason(), q.getAnsweredBy(), q.getCreatedAt(), q.getAnsweredAt());
        }
    }
}
