package com.biharibazaar.api.issue.repository;

import com.biharibazaar.api.issue.domain.OrderIssuePhoto;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OrderIssuePhotoRepository extends JpaRepository<OrderIssuePhoto, Long> {

    List<OrderIssuePhoto> findByOrderIdAndIssueIdIsNullOrderByIdAsc(Long orderId);

    List<OrderIssuePhoto> findByIssueIdInOrderByIdAsc(Collection<Long> issueIds);

    Optional<OrderIssuePhoto> findByPublicIdAndOrderId(String publicId, Long orderId);

    Optional<OrderIssuePhoto> findByPublicIdAndIssueId(String publicId, Long issueId);
}
