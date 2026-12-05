package com.biharibazaar.api.review.service;

import com.biharibazaar.api.catalog.domain.Product;
import com.biharibazaar.api.catalog.repository.ProductRepository;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.issue.service.PhotoFile;
import com.biharibazaar.api.media.storage.PrivateFileStore;
import com.biharibazaar.api.review.domain.ProductReview;
import com.biharibazaar.api.review.domain.ProductReviewPhoto;
import com.biharibazaar.api.review.domain.ReviewStatus;
import com.biharibazaar.api.review.dto.PublicReviewResponse;
import com.biharibazaar.api.review.dto.RatingSummaryResponse;
import com.biharibazaar.api.review.repository.ProductReviewPhotoRepository;
import com.biharibazaar.api.review.repository.ProductReviewRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class PublicReviewServiceImpl implements PublicReviewService {

    private final ProductRepository productRepository;
    private final ProductReviewRepository reviewRepository;
    private final ProductReviewPhotoRepository photoRepository;
    private final ReviewStats stats;
    private final ReviewViews views;
    private final PrivateFileStore files;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PublicReviewResponse> list(String productSlug, Integer rating, ReviewSort sort, int page, int size) {
        Product product = requireProduct(productSlug);
        Specification<ProductReview> spec = (root, query, cb) -> cb.and(
                cb.equal(root.get("productId"), product.getId()),
                cb.equal(root.get("status"), ReviewStatus.APPROVED),
                cb.isNull(root.get("deletedAt")));
        if (rating != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("rating"), rating));
        }
        Page<ProductReview> reviews = reviewRepository.findAll(spec, PageRequest.of(page, size, sort.sort()));
        Map<Long, List<ProductReviewPhoto>> photos = views.photos(reviews.getContent().stream().map(ProductReview::getId).toList());
        return PageResponse.of(reviews, review -> views.publicView(review, photos.get(review.getId())));
    }

    @Override
    @Transactional(readOnly = true)
    public RatingSummaryResponse rating(String productSlug) {
        return stats.summary(requireProduct(productSlug).getId());
    }

    @Override
    @Transactional(readOnly = true)
    public PhotoFile photo(String photoPublicId) {
        ProductReviewPhoto photo = photoRepository.findByPublicId(photoPublicId)
                .filter(found -> found.getReviewId() != null)
                .filter(found -> reviewRepository.findById(found.getReviewId()).filter(ProductReview::isPublic).isPresent())
                .orElseThrow(() -> NotFoundException.of("Photo", photoPublicId));
        return new PhotoFile(photo.getContentType(), files.read(photo.getFileKey()));
    }

    private Product requireProduct(String slug) {
        return productRepository.findLiveBySlug(slug)
                .filter(Product::isVisibleOnStorefront)
                .orElseThrow(() -> NotFoundException.of("Product", slug));
    }
}
