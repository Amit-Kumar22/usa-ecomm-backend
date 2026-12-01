package com.biharibazaar.api.issue.repository;

import com.biharibazaar.api.issue.domain.IssueStatus;
import com.biharibazaar.api.issue.domain.OrderIssue;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface OrderIssueRepository extends JpaRepository<OrderIssue, Long> {

    List<OrderIssue> findByOrderIdOrderByIdDesc(Long orderId);

    Optional<OrderIssue> findByPublicId(String publicId);

    /** Only the order id, so that the report is first loaded under the order's lock. */
    @Query("select i.orderId from OrderIssue i where i.publicId = :publicId")
    Optional<Long> findOrderId(@Param("publicId") String publicId);

    Page<OrderIssue> findByStatusOrderByIdAsc(IssueStatus status, Pageable pageable);

    Page<OrderIssue> findAllByOrderByIdDesc(Pageable pageable);
}
