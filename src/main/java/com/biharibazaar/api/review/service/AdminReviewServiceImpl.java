package com.biharibazaar.api.review.service;

import com.biharibazaar.api.catalog.domain.Product;
import com.biharibazaar.api.catalog.repository.ProductRepository;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.tx.LockRetryTemplate;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.issue.service.PhotoFile;
import com.biharibazaar.api.media.storage.PrivateFileStore;
import com.biharibazaar.api.notification.NotificationService;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.repository.CustomerOrderRepository;
import com.biharibazaar.api.review.domain.ProductReview;
import com.biharibazaar.api.review.domain.ProductReviewPhoto;
import com.biharibazaar.api.review.domain.ReviewStatus;
import com.biharibazaar.api.review.dto.AdminReviewResponse;
import com.biharibazaar.api.review.dto.RejectReviewRequest;
import com.biharibazaar.api.review.repository.ProductReviewPhotoRepository;
import com.biharibazaar.api.review.repository.ProductReviewRepository;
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
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
public class AdminReviewServiceImpl implements AdminReviewService {

    private final LockRetryTemplate transactions;
    private final ProductReviewRepository reviewRepository;
    private final ProductReviewPhotoRepository photoRepository;
    private final ProductRepository productRepository;
    private final CustomerOrderRepository orderRepository;
    private final UserRepository userRepository;
    private final UserRecipients userRecipients;
    private final NotificationService notificationService;
    private final ReviewStats stats;
    private final PrivateFileStore files;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminReviewResponse> list(ReviewStatus status, String productId, Integer rating, int page, int size) {
        Specification<ProductReview> spec = (root, query, cb) -> cb.isNull(root.get("deletedAt"));
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (rating != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("rating"), rating));
        }
        if (productId != null && !productId.isBlank()) {
            Long id = productRepository.findByPublicIdAndDeletedAtIsNull(productId.strip()).map(Product::getId).orElse(-1L);
            spec = spec.and((root, query, cb) -> cb.equal(root.get("productId"), id));
        }
        Sort sort = status == ReviewStatus.PENDING
                ? Sort.by(Sort.Order.asc("submittedAt"), Sort.Order.asc("id"))
                : Sort.by(Sort.Order.desc("submittedAt"), Sort.Order.desc("id"));
        Page<ProductReview> reviews = reviewRepository.findAll(spec, PageRequest.of(page, size, sort));
        Views views = views(reviews.getContent());
        return PageResponse.of(reviews, views::view);
    }

    @Override
    @Transactional(readOnly = true)
    public AdminReviewResponse get(String reviewId) {
        ProductReview review = require(reviewId);
        return views(List.of(review)).view(review);
    }

    @Override
    @Transactional(readOnly = true)
    public PhotoFile photo(String reviewId, String photoId) {
        ProductReviewPhoto photo = photoRepository.findByPublicIdAndReviewId(photoId, require(reviewId).getId())
                .orElseThrow(() -> NotFoundException.of("Photo", photoId));
        return new PhotoFile(photo.getContentType(), files.read(photo.getFileKey()));
    }

    @Override
    public AdminReviewResponse approve(String reviewId) {
        String moderator = CurrentUser.publicId();
        Long id = require(reviewId).getId();
        return transactions.execute(() -> {
            ProductReview review = lock(id, reviewId);
            if (review.getStatus() != ReviewStatus.APPROVED) {
                review.approve(moderator, Instant.now(clock));
                stats.refresh(review.getProductId());
                notifyAuthor(review);
                log.info("Review {} approved by {}", review.getPublicId(), moderator);
            }
            return views(List.of(review)).view(review);
        });
    }

    @Override
    public AdminReviewResponse reject(String reviewId, RejectReviewRequest request) {
        String moderator = CurrentUser.publicId();
        Long id = require(reviewId).getId();
        String reason = request.reason().strip();
        return transactions.execute(() -> {
            ProductReview review = lock(id, reviewId);
            if (review.getStatus() != ReviewStatus.REJECTED || !reason.equals(review.getRejectionReason())) {
                boolean wasPublic = review.isPublic();
                review.reject(moderator, reason, Instant.now(clock));
                if (wasPublic) {
                    stats.refresh(review.getProductId());
                }
                notifyAuthor(review);
                log.info("Review {} rejected by {}", review.getPublicId(), moderator);
            }
            return views(List.of(review)).view(review);
        });
    }

    private ProductReview require(String reviewId) {
        return reviewRepository.findByPublicId(reviewId)
                .filter(review -> !review.isDeleted())
                .orElseThrow(() -> NotFoundException.of("Review", reviewId));
    }

    private ProductReview lock(Long id, String reviewId) {
        return reviewRepository.findByIdForUpdate(id)
                .filter(review -> !review.isDeleted())
                .orElseThrow(() -> NotFoundException.of("Review", reviewId));
    }

    private void notifyAuthor(ProductReview review) {
        Product product = productRepository.findById(review.getProductId()).orElseThrow();
        userRecipients.forUser(review.getUserId()).ifPresent(recipient -> notificationService.sendReviewModerated(recipient,
                new NotificationService.ReviewModeration(review.getPublicId(), product.getPublicId(), product.getSlug(),
                        product.getName(), review.getStatus() == ReviewStatus.APPROVED, review.getRejectionReason(),
                        review.getModeratedAt())));
    }

    private Views views(Collection<ProductReview> reviews) {
        Map<Long, Product> products = productRepository.findAllById(
                        reviews.stream().map(ProductReview::getProductId).distinct().toList()).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        Map<Long, User> users = userRepository.findAllById(
                        reviews.stream().map(ProductReview::getUserId).distinct().toList()).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        Map<Long, CustomerOrder> orders = orderRepository.findAllById(
                        reviews.stream().map(ProductReview::getOrderId).distinct().toList()).stream()
                .collect(Collectors.toMap(CustomerOrder::getId, Function.identity()));
        Map<Long, List<String>> photos = reviews.isEmpty() ? Map.of()
                : photoRepository.findByReviewIdInOrderByIdAsc(reviews.stream().map(ProductReview::getId).toList()).stream()
                .collect(Collectors.groupingBy(ProductReviewPhoto::getReviewId,
                        Collectors.mapping(ProductReviewPhoto::getPublicId, Collectors.toList())));
        return new Views(products, users, orders, photos);
    }

    private record Views(Map<Long, Product> products, Map<Long, User> users, Map<Long, CustomerOrder> orders,
                         Map<Long, List<String>> photos) {

        AdminReviewResponse view(ProductReview review) {
            Product product = products.get(review.getProductId());
            User user = users.get(review.getUserId());
            CustomerOrder order = orders.get(review.getOrderId());
            return new AdminReviewResponse(review.getPublicId(), product == null ? null : product.getPublicId(),
                    product == null ? null : product.getSlug(), product == null ? null : product.getName(),
                    user == null ? null : user.getPublicId(), review.getAuthorName(),
                    order == null ? null : order.getPublicId(), order == null ? null : order.getOrderNumber(),
                    review.getRating(), review.getTitle(), review.getBody(), review.getStatus(), review.getRejectionReason(),
                    photos.getOrDefault(review.getId(), List.of()), review.getModeratedBy(), review.getModeratedAt(),
                    review.getSubmittedAt(), review.isDeleted());
        }
    }
}
