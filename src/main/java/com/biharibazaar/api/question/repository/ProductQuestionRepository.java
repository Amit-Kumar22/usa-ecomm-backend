package com.biharibazaar.api.question.repository;

import com.biharibazaar.api.question.domain.ProductQuestion;
import com.biharibazaar.api.question.domain.QuestionStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.Instant;
import java.util.Optional;

public interface ProductQuestionRepository extends JpaRepository<ProductQuestion, Long>,
        JpaSpecificationExecutor<ProductQuestion> {

    Optional<ProductQuestion> findByPublicIdAndDeletedAtIsNull(String publicId);

    Page<ProductQuestion> findByProductIdAndStatusAndDeletedAtIsNull(Long productId, QuestionStatus status, Pageable pageable);

    Page<ProductQuestion> findByUserIdAndDeletedAtIsNullOrderByIdDesc(Long userId, Pageable pageable);

    long countByUserIdAndCreatedAtAfter(Long userId, Instant after);
}
