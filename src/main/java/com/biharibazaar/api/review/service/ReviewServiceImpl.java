package com.biharibazaar.api.review.service;

import com.biharibazaar.api.catalog.domain.Product;
import com.biharibazaar.api.catalog.mapper.CatalogMapper;
import com.biharibazaar.api.catalog.repository.ProductRepository;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.ForbiddenException;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.common.tx.AfterCommit;
import com.biharibazaar.api.common.tx.LockRetryTemplate;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.issue.service.PhotoFile;
import com.biharibazaar.api.media.config.MediaProperties;
import com.biharibazaar.api.media.domain.MediaContentType;
import com.biharibazaar.api.media.storage.PrivateFileStore;
import com.biharibazaar.api.review.domain.ProductReview;
import com.biharibazaar.api.review.domain.ProductReviewPhoto;
import com.biharibazaar.api.review.dto.MyReviewResponse;
import com.biharibazaar.api.review.dto.ReviewEligibilityResponse;
import com.biharibazaar.api.review.dto.ReviewPhotoResponse;
import com.biharibazaar.api.review.dto.ReviewRequest;
import com.biharibazaar.api.review.dto.ReviewableProductResponse;
import com.biharibazaar.api.review.repository.ProductReviewPhotoRepository;
import com.biharibazaar.api.review.repository.ProductReviewRepository;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.service.UserLookup;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReviewServiceImpl implements ReviewService {

    static final int MAX_PHOTOS = 5;
    private static final int MAX_UNUSED_PHOTOS = 10;
    private static final Duration KEEP_UNUSED_PHOTOS = Duration.ofDays(1);
    private static final int REVIEWABLE_LIMIT = 20;

    private final LockRetryTemplate transactions;
    private final ProductReviewRepository reviewRepository;
    private final ProductReviewPhotoRepository photoRepository;
    private final ProductRepository productRepository;
    private final UserLookup userLookup;
    private final ReviewStats stats;
    private final ReviewViews views;
    private final CatalogMapper catalogMapper;
    private final PrivateFileStore files;
    private final MediaProperties mediaProperties;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<MyReviewResponse> mine(String userPublicId, int page, int size) {
        User user = userLookup.requireActiveCaller(userPublicId);
        Page<ProductReview> reviews = reviewRepository.findByUserIdAndDeletedAtIsNullOrderByIdDesc(user.getId(),
                PageRequest.of(page, size));
        Map<Long, Product> products = productRepository.findAllById(reviews.getContent().stream()
                        .map(ProductReview::getProductId).distinct().toList()).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        Map<Long, List<ProductReviewPhoto>> photos = views.photos(reviews.getContent().stream().map(ProductReview::getId).toList());
        return PageResponse.of(reviews, review -> views.myView(review, products.get(review.getProductId()),
                photos.get(review.getId())));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReviewableProductResponse> reviewable(String userPublicId) {
        User user = userLookup.requireActiveCaller(userPublicId);
        Set<Long> reviewed = reviewRepository.findByUserIdAndDeletedAtIsNull(user.getId()).stream()
                .map(ProductReview::getProductId).collect(Collectors.toSet());
        List<String> delivered = reviewRepository.findDeliveredProductIds(user.getId(), REVIEWABLE_LIMIT + reviewed.size());
        Map<String, Product> products = productRepository.findByPublicIdInAndDeletedAtIsNull(delivered).stream()
                .collect(Collectors.toMap(Product::getPublicId, Function.identity()));
        return delivered.stream().map(products::get).filter(Objects::nonNull)
                .filter(Product::isVisibleOnStorefront)
                .filter(product -> !reviewed.contains(product.getId()))
                .limit(REVIEWABLE_LIMIT)
                .map(product -> new ReviewableProductResponse(product.getPublicId(), product.getSlug(), product.getName(),
                        catalogMapper.primaryImageUrl(product)))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ReviewEligibilityResponse eligibility(String userPublicId, String productPublicId) {
        User user = userLookup.requireActiveCaller(userPublicId);
        Product product = requireProduct(productPublicId);
        ProductReview existing = reviewRepository.findByProductIdAndUserId(product.getId(), user.getId())
                .filter(review -> !review.isDeleted()).orElse(null);
        if (existing != null) {
            return new ReviewEligibilityResponse(product.getPublicId(), false, "ALREADY_REVIEWED", existing.getPublicId());
        }
        boolean delivered = reviewRepository.findDeliveredOrderId(user.getId(), product.getPublicId()).isPresent();
        return new ReviewEligibilityResponse(product.getPublicId(), delivered, delivered ? null : "NOT_DELIVERED", null);
    }

    @Override
    public ReviewPhotoResponse uploadPhoto(String userPublicId, MultipartFile file) {
        Long userId = userLookup.requireActiveCaller(userPublicId).getId();
        byte[] content = read(file);
        MediaContentType type = MediaContentType.detect(content).orElseThrow(() -> ValidationException.ofField("file",
                "must be a JPEG, PNG or WebP image", "ContentType"));
        String key = files.save(content);
        List<String> unused = new ArrayList<>();
        boolean saved = false;
        try {
            ProductReviewPhoto photo = transactions.execute(() -> {
                unused.clear();
                userLookup.requireActiveCaller(userPublicId);
                unused.addAll(removeUnused(userId));
                return photoRepository.saveAndFlush(new ProductReviewPhoto(userId, key, type.mimeType(), content.length));
            });
            saved = true;
            return new ReviewPhotoResponse(photo.getPublicId(), ReviewViews.MY_PHOTO_PATH + photo.getPublicId());
        } finally {
            (saved ? unused : List.of(key)).forEach(this::deleteQuietly);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public PhotoFile photo(String userPublicId, String photoPublicId) {
        Long userId = userLookup.requireActiveCaller(userPublicId).getId();
        ProductReviewPhoto photo = photoRepository.findByPublicIdAndUserId(photoPublicId, userId)
                .orElseThrow(() -> NotFoundException.of("Photo", photoPublicId));
        return new PhotoFile(photo.getContentType(), files.read(photo.getFileKey()));
    }

    @Override
    public MyReviewResponse create(String userPublicId, ReviewRequest request) {
        if (request.productId() == null || request.productId().isBlank()) {
            throw ValidationException.ofField("productId", "must not be blank", "NotBlank");
        }
        List<String> removedFiles = new ArrayList<>();
        MyReviewResponse response = transactions.execute(() -> {
            removedFiles.clear();
            Product product = requireProduct(request.productId().strip());
            User user = userLookup.requireActiveCaller(userPublicId);
            Long orderId = requireDeliveredOrder(user, product);
            ProductReview review = reviewRepository.findByProductIdAndUserIdForUpdate(product.getId(), user.getId())
                    .orElse(null);
            Instant now = Instant.now(clock);
            if (review != null && !review.isDeleted()) {
                throw new ConflictException(ErrorCode.REVIEW_ALREADY_EXISTS,
                        "You have already reviewed this product. Edit your review instead.");
            }
            if (review == null) {
                review = reviewRepository.saveAndFlush(new ProductReview(product.getId(), user.getId(), orderId,
                        content(request), ReviewViews.authorName(user.getFullName()), now));
            } else {
                removedFiles.addAll(detachAll(review));
                review.write(orderId, content(request), ReviewViews.authorName(user.getFullName()), now);
            }
            List<ProductReviewPhoto> photos = attach(review, user.getId(), request.photoIds(), List.of(), removedFiles);
            log.info("Review {} submitted for moderation", review.getPublicId());
            return views.myView(review, product, photos);
        });
        AfterCommit.run(() -> removedFiles.forEach(this::deleteQuietly));
        return response;
    }

    @Override
    public MyReviewResponse update(String userPublicId, String reviewPublicId, ReviewRequest request) {
        List<String> removedFiles = new ArrayList<>();
        MyReviewResponse response = transactions.execute(() -> {
            removedFiles.clear();
            User user = userLookup.requireActiveCaller(userPublicId);
            ProductReview review = requireOwnForUpdate(user, reviewPublicId);
            Product product = productRepository.findById(review.getProductId()).orElseThrow();
            Long orderId = requireDeliveredOrder(user, product);
            boolean wasPublic = review.isPublic();
            review.write(orderId, content(request), ReviewViews.authorName(user.getFullName()), Instant.now(clock));
            List<ProductReviewPhoto> current = photoRepository.findByReviewIdOrderByIdAsc(review.getId());
            List<ProductReviewPhoto> photos = attach(review, user.getId(), request.photoIds(), current, removedFiles);
            if (wasPublic) {
                stats.refresh(review.getProductId());
            }
            return views.myView(review, product, photos);
        });
        AfterCommit.run(() -> removedFiles.forEach(this::deleteQuietly));
        return response;
    }

    @Override
    public void delete(String userPublicId, String reviewPublicId) {
        List<String> removedFiles = new ArrayList<>();
        transactions.execute(() -> {
            removedFiles.clear();
            User user = userLookup.requireActiveCaller(userPublicId);
            ProductReview review = requireOwnForUpdate(user, reviewPublicId);
            boolean wasPublic = review.isPublic();
            review.delete(Instant.now(clock));
            removedFiles.addAll(detachAll(review));
            if (wasPublic) {
                stats.refresh(review.getProductId());
            }
            return null;
        });
        removedFiles.forEach(this::deleteQuietly);
    }

    private Product requireProduct(String productPublicId) {
        return productRepository.findByPublicIdAndDeletedAtIsNull(productPublicId)
                .filter(Product::isVisibleOnStorefront)
                .orElseThrow(() -> NotFoundException.of("Product", productPublicId));
    }

    private Long requireDeliveredOrder(User user, Product product) {
        return reviewRepository.findDeliveredOrderId(user.getId(), product.getPublicId())
                .orElseThrow(() -> new ForbiddenException(ErrorCode.REVIEW_NOT_ALLOWED,
                        "Only customers who received this product can review it."));
    }

    private ProductReview requireOwnForUpdate(User user, String reviewPublicId) {
        ProductReview review = reviewRepository.findByPublicId(reviewPublicId)
                .filter(found -> found.getUserId().equals(user.getId()))
                .orElseThrow(() -> NotFoundException.of("Review", reviewPublicId));
        review = reviewRepository.findByIdForUpdate(review.getId()).orElseThrow();
        if (review.isDeleted()) {
            throw NotFoundException.of("Review", reviewPublicId);
        }
        return review;
    }

    private static ProductReview.Content content(ReviewRequest request) {
        return new ProductReview.Content(request.rating(), request.title().strip(), request.body().strip());
    }

    /**
     * Makes the review's photos exactly the requested ones: kept photos stay, new uploads are attached and
     * the rest are deleted.
     */
    private List<ProductReviewPhoto> attach(ProductReview review, Long userId, Collection<String> requestedIds,
                                            List<ProductReviewPhoto> current, List<String> removedFiles) {
        Set<String> wanted = requestedIds == null ? Set.of()
                : requestedIds.stream().map(String::strip).collect(Collectors.toCollection(LinkedHashSet::new));
        if (wanted.size() > MAX_PHOTOS) {
            throw ValidationException.ofField("photoIds", "at most " + MAX_PHOTOS + " photos", "Size");
        }
        Map<String, ProductReviewPhoto> available = new LinkedHashMap<>();
        current.forEach(photo -> available.put(photo.getPublicId(), photo));
        photoRepository.findByUserIdAndReviewIdIsNullOrderByIdAsc(userId)
                .forEach(photo -> available.put(photo.getPublicId(), photo));
        if (!available.keySet().containsAll(wanted)) {
            throw ValidationException.ofField("photoIds", "contains an unknown or already used photo", "Exists");
        }
        List<ProductReviewPhoto> removed = current.stream().filter(photo -> !wanted.contains(photo.getPublicId())).toList();
        photoRepository.deleteAll(removed);
        removed.forEach(photo -> removedFiles.add(photo.getFileKey()));
        List<ProductReviewPhoto> photos = wanted.stream().map(available::get).toList();
        photos.forEach(photo -> photo.useIn(review));
        return photos;
    }

    private List<String> detachAll(ProductReview review) {
        List<ProductReviewPhoto> photos = photoRepository.findByReviewIdOrderByIdAsc(review.getId());
        photoRepository.deleteAll(photos);
        return photos.stream().map(ProductReviewPhoto::getFileKey).toList();
    }

    /**
     * Removes photos that were uploaded but never used, so that they do not block new ones.
     *
     * @return the files to delete once the transaction has succeeded
     */
    private List<String> removeUnused(Long userId) {
        Instant before = Instant.now(clock).minus(KEEP_UNUSED_PHOTOS);
        Map<Boolean, List<ProductReviewPhoto>> photos = photoRepository.findByUserIdAndReviewIdIsNullOrderByIdAsc(userId)
                .stream().collect(Collectors.partitioningBy(photo -> photo.getCreatedAt().isBefore(before)));
        if (photos.get(false).size() >= MAX_UNUSED_PHOTOS) {
            throw new ConflictException(ErrorCode.REVIEW_NOT_ALLOWED,
                    "Too many photos. Use the uploaded ones in a review first.");
        }
        photoRepository.deleteAll(photos.get(true));
        return photos.get(true).stream().map(ProductReviewPhoto::getFileKey).toList();
    }

    private byte[] read(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ValidationException.ofField("file", "must not be empty", "NotEmpty");
        }
        if (file.getSize() > mediaProperties.maxUploadBytes()) {
            throw ValidationException.ofField("file", "must be at most " + mediaProperties.maxUploadBytes() + " bytes", "Size");
        }
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not read the uploaded file", ex);
        }
    }

    private void deleteQuietly(String key) {
        try {
            files.delete(key);
        } catch (RuntimeException ex) {
            log.warn("Could not delete unused file {}", key, ex);
        }
    }
}
