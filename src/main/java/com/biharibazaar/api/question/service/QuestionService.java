package com.biharibazaar.api.question.service;

import com.biharibazaar.api.catalog.domain.Product;
import com.biharibazaar.api.catalog.repository.ProductRepository;
import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.text.PublicNames;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.question.domain.ProductQuestion;
import com.biharibazaar.api.question.domain.QuestionStatus;
import com.biharibazaar.api.question.dto.AskQuestionRequest;
import com.biharibazaar.api.question.dto.MyQuestionResponse;
import com.biharibazaar.api.question.dto.PublicQuestionResponse;
import com.biharibazaar.api.question.repository.ProductQuestionRepository;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.service.UserLookup;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Asking questions and reading answered ones.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class QuestionService {

    /** Questions one customer may ask per day, across all products. */
    static final int DAILY_LIMIT = 10;

    private final ProductQuestionRepository questions;
    private final ProductRepository productRepository;
    private final UserLookup userLookup;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PageResponse<PublicQuestionResponse> answered(String productSlug, int page, int size) {
        Product product = productRepository.findLiveBySlug(productSlug)
                .filter(Product::isVisibleOnStorefront)
                .orElseThrow(() -> NotFoundException.of("Product", productSlug));
        Page<ProductQuestion> found = questions.findByProductIdAndStatusAndDeletedAtIsNull(product.getId(),
                QuestionStatus.ANSWERED, PageRequest.of(page, size,
                        Sort.by(Sort.Order.desc("answeredAt"), Sort.Order.desc("id"))));
        return PageResponse.of(found, q -> new PublicQuestionResponse(q.getPublicId(), q.getQuestion(), q.getAuthorName(),
                q.getCreatedAt(), q.getAnswer(), q.getAnsweredAt()));
    }

    @Transactional
    public MyQuestionResponse ask(String userPublicId, AskQuestionRequest request) {
        User user = userLookup.requireActiveCaller(userPublicId);
        Product product = productRepository.findByPublicIdAndDeletedAtIsNull(request.productId().strip())
                .filter(Product::isVisibleOnStorefront)
                .orElseThrow(() -> NotFoundException.of("Product", request.productId()));
        Instant now = Instant.now(clock);
        if (questions.countByUserIdAndCreatedAtAfter(user.getId(), now.minus(Duration.ofDays(1))) >= DAILY_LIMIT) {
            throw new BusinessRuleException("You can ask up to " + DAILY_LIMIT + " questions a day. Please try tomorrow.");
        }
        ProductQuestion question = questions.save(new ProductQuestion(product.getId(), user.getId(),
                request.question().strip(), PublicNames.shortName(user.getFullName())));
        log.info("Question {} asked about product {}", question.getPublicId(), product.getPublicId());
        return view(question, product);
    }

    @Transactional(readOnly = true)
    public PageResponse<MyQuestionResponse> mine(String userPublicId, int page, int size) {
        User user = userLookup.requireActiveCaller(userPublicId);
        Page<ProductQuestion> found = questions.findByUserIdAndDeletedAtIsNullOrderByIdDesc(user.getId(),
                PageRequest.of(page, size));
        Map<Long, Product> products = productRepository.findAllById(found.getContent().stream()
                        .map(ProductQuestion::getProductId).distinct().toList()).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        return PageResponse.of(found, q -> view(q, products.get(q.getProductId())));
    }

    @Transactional
    public void delete(String userPublicId, String questionId) {
        User user = userLookup.requireActiveCaller(userPublicId);
        ProductQuestion question = questions.findByPublicIdAndDeletedAtIsNull(questionId)
                .filter(q -> user.getId().equals(q.getUserId()))
                .orElseThrow(() -> NotFoundException.of("Question", questionId));
        question.delete(Instant.now(clock));
    }

    static MyQuestionResponse view(ProductQuestion q, Product product) {
        return new MyQuestionResponse(q.getPublicId(), product == null ? null : product.getPublicId(),
                product == null ? null : product.getSlug(), product == null ? null : product.getName(), q.getQuestion(),
                q.getStatus(), q.getStatus() == QuestionStatus.ANSWERED ? q.getAnswer() : null,
                q.getStatus() == QuestionStatus.REJECTED ? q.getRejectionReason() : null, q.getCreatedAt(),
                q.getStatus() == QuestionStatus.ANSWERED ? q.getAnsweredAt() : null);
    }
}
