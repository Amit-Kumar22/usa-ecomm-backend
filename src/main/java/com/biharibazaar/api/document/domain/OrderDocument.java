package com.biharibazaar.api.document.domain;

import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.Objects;

/**
 * A PDF that was made for an order. Documents never change: making one again adds a new version, and the
 * newest one counts.
 */
@Getter
@Entity
@Immutable
@Table(name = "order_documents")
public class OrderDocument extends BaseEntity {

    @Column(name = "order_id", nullable = false, updatable = false)
    private Long orderId;

    @Column(name = "shipment_id", updatable = false)
    private Long shipmentId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "type", nullable = false, length = 24, updatable = false)
    private DocumentType type;

    @Column(name = "document_number", nullable = false, length = 48, updatable = false)
    private String documentNumber;

    @Column(name = "file_key", nullable = false, length = 255, updatable = false)
    private String fileKey;

    @Column(name = "size_bytes", nullable = false, updatable = false)
    private int sizeBytes;

    protected OrderDocument() {
        // Required by JPA.
    }

    public OrderDocument(Long orderId, Long shipmentId, DocumentType type, String documentNumber, String fileKey,
                         int sizeBytes) {
        this.orderId = Objects.requireNonNull(orderId);
        this.shipmentId = shipmentId;
        this.type = Objects.requireNonNull(type);
        this.documentNumber = Objects.requireNonNull(documentNumber);
        this.fileKey = Objects.requireNonNull(fileKey);
        this.sizeBytes = sizeBytes;
    }
}
