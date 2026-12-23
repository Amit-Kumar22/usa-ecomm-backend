package com.biharibazaar.api.returns.repository;

import com.biharibazaar.api.returns.domain.ReturnRequest;
import com.biharibazaar.api.returns.domain.ReturnStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ReturnRequestRepository extends JpaRepository<ReturnRequest, Long> {

    Optional<ReturnRequest> findByPublicId(String publicId);

    Optional<ReturnRequest> findByPublicIdAndUserId(String publicId, Long userId);

    Page<ReturnRequest> findByUserIdOrderByIdDesc(Long userId, Pageable pageable);

    Page<ReturnRequest> findByStatusOrderByIdDesc(ReturnStatus status, Pageable pageable);

    Page<ReturnRequest> findAllByOrderByIdDesc(Pageable pageable);

    List<ReturnRequest> findByOrderId(Long orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ReturnRequest r where r.id = :id")
    Optional<ReturnRequest> findByIdForUpdate(@Param("id") Long id);
}
