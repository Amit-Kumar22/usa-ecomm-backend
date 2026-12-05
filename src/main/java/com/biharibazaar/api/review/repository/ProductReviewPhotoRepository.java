package com.biharibazaar.api.review.repository;

import com.biharibazaar.api.review.domain.ProductReviewPhoto;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductReviewPhotoRepository extends JpaRepository<ProductReviewPhoto, Long> {

    List<ProductReviewPhoto> findByUserIdAndReviewIdIsNullOrderByIdAsc(Long userId);

    List<ProductReviewPhoto> findByReviewIdOrderByIdAsc(Long reviewId);

    List<ProductReviewPhoto> findByReviewIdInOrderByIdAsc(Collection<Long> reviewIds);

    Optional<ProductReviewPhoto> findByPublicId(String publicId);

    List<ProductReviewPhoto> findByUserId(Long userId);

    Optional<ProductReviewPhoto> findByPublicIdAndUserId(String publicId, Long userId);

    Optional<ProductReviewPhoto> findByPublicIdAndReviewId(String publicId, Long reviewId);
}
