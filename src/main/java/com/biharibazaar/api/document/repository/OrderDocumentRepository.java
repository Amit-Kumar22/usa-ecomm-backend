package com.biharibazaar.api.document.repository;

import com.biharibazaar.api.document.domain.DocumentType;
import com.biharibazaar.api.document.domain.OrderDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface OrderDocumentRepository extends JpaRepository<OrderDocument, Long> {

    Optional<OrderDocument> findByPublicId(String publicId);

    Optional<OrderDocument> findFirstByOrderIdAndTypeOrderByIdDesc(Long orderId, DocumentType type);

    List<OrderDocument> findByOrderIdOrderByIdDesc(Long orderId);

    boolean existsByShipmentIdAndTypeAndCreatedAtGreaterThanEqual(Long shipmentId, DocumentType type, Instant since);
}
