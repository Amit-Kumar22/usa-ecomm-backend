package com.biharibazaar.api.segment.repository;

import com.biharibazaar.api.segment.domain.CustomerSegment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CustomerSegmentRepository extends JpaRepository<CustomerSegment, Long> {

    Optional<CustomerSegment> findByPublicId(String publicId);

    boolean existsByNameIgnoreCase(String name);

    List<CustomerSegment> findAllByOrderByNameAsc();
}
