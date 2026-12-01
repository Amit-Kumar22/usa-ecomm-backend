package com.biharibazaar.api.document.service;

import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.sequence.DocumentNumberService;
import com.biharibazaar.api.common.tx.LockRetryTemplate;
import com.biharibazaar.api.company.domain.CompanySettings;
import com.biharibazaar.api.company.service.CompanySettingsService;
import com.biharibazaar.api.document.domain.DocumentType;
import com.biharibazaar.api.document.domain.OrderDocument;
import com.biharibazaar.api.document.dto.DocumentResponse;
import com.biharibazaar.api.document.repository.OrderDocumentRepository;
import com.biharibazaar.api.media.storage.PrivateFileStore;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.repository.CustomerOrderRepository;
import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.shipping.domain.Shipment;
import com.biharibazaar.api.shipping.domain.ShipmentStatus;
import com.biharibazaar.api.shipping.repository.ShipmentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Files are made and stored outside the transaction that records them. A file that cannot be recorded is
 * deleted again.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderDocumentServiceImpl implements OrderDocumentService {

    private final LockRetryTemplate transactions;
    private final CustomerOrderRepository orderRepository;
    private final ShipmentRepository shipmentRepository;
    private final OrderDocumentRepository documentRepository;
    private final CompanySettingsService companySettings;
    private final DocumentNumberService documentNumbers;
    private final PdfDocuments pdfs;
    private final PrivateFileStore files;
    private final Clock clock;

    @Override
    public PdfFile customerInvoice(Long orderId) {
        Optional<OrderDocument> existing =
                documentRepository.findFirstByOrderIdAndTypeOrderByIdDesc(orderId, DocumentType.CUSTOMER_INVOICE);
        if (existing.isPresent()) {
            return file(existing.get());
        }
        CompanySettings seller = companySettings.require(false);
        transactions.execute(() -> requireInvoiceable(orderRepository.findById(orderId).orElseThrow()));
        String number = documentNumbers.next(DocumentNumberService.DocumentType.INVOICE);
        byte[] pdf = transactions.execute(() -> pdfs.customerInvoice(orderRepository.findById(orderId).orElseThrow(),
                seller, number, Instant.now(clock)));
        String key = files.save(pdf);
        return file(record(List.of(key), () -> {
            orderRepository.findByIdForUpdate(orderId).orElseThrow();
            // Another request may have been faster; its invoice stays the only one.
            return documentRepository.findFirstByOrderIdAndTypeOrderByIdDesc(orderId, DocumentType.CUSTOMER_INVOICE)
                    .orElseGet(() -> documentRepository.save(new OrderDocument(orderId, null,
                            DocumentType.CUSTOMER_INVOICE, number, key, pdf.length)));
        }, document -> List.of(document.getFileKey())));
    }

    @Override
    @PreAuthorize(Role.HAS_WAREHOUSE)
    public List<DocumentResponse> createShippingDocuments(String orderPublicId) {
        CompanySettings exporter = companySettings.require(true);
        Made made = transactions.execute(() -> {
            CustomerOrder order = orderRepository.findByPublicId(orderPublicId)
                    .orElseThrow(() -> NotFoundException.of("Order", orderPublicId));
            Shipment shipment = packed(order.getId());
            Instant now = Instant.now(clock);
            String invoiceNumber = "CI-" + shipment.getStockReference();
            String listNumber = "PL-" + shipment.getStockReference();
            return new Made(order.getId(), shipment.getId(), shipment.getVersion(),
                    invoiceNumber, pdfs.commercialInvoice(order, shipment, exporter, invoiceNumber, now),
                    listNumber, pdfs.packingList(order, shipment, exporter, listNumber, now));
        });
        String invoiceKey = files.save(made.invoice());
        String listKey;
        try {
            listKey = files.save(made.packingList());
        } catch (RuntimeException ex) {
            files.delete(invoiceKey);
            throw ex;
        }
        record(List.of(invoiceKey, listKey), () -> {
            orderRepository.findByIdForUpdate(made.orderId()).orElseThrow();
            Shipment current = packed(made.orderId());
            if (!current.getId().equals(made.shipmentId()) || !current.getVersion().equals(made.shipmentVersion())) {
                throw new ConflictException(ErrorCode.SHIPMENT_STATE_CONFLICT, "The parcel has just changed. Try again.");
            }
            return documentRepository.saveAll(List.of(
                    new OrderDocument(made.orderId(), made.shipmentId(), DocumentType.COMMERCIAL_INVOICE,
                            made.invoiceNumber(), invoiceKey, made.invoice().length),
                    new OrderDocument(made.orderId(), made.shipmentId(), DocumentType.PACKING_LIST,
                            made.listNumber(), listKey, made.packingList().length)));
        }, saved -> saved.stream().map(OrderDocument::getFileKey).toList());
        return list(orderPublicId);
    }

    @Override
    @PreAuthorize(Role.HAS_WAREHOUSE)
    public List<DocumentResponse> list(String orderPublicId) {
        return transactions.execute(() -> {
            CustomerOrder order = orderRepository.findByPublicId(orderPublicId)
                    .orElseThrow(() -> NotFoundException.of("Order", orderPublicId));
            Map<Long, String> shipmentIds = shipmentRepository.findByOrderIdOrderByIdAsc(order.getId()).stream()
                    .collect(Collectors.toMap(Shipment::getId, Shipment::getPublicId));
            return documentRepository.findByOrderIdOrderByIdDesc(order.getId()).stream()
                    .map(document -> new DocumentResponse(document.getPublicId(), document.getType(),
                            document.getDocumentNumber(),
                            document.getShipmentId() == null ? null : shipmentIds.get(document.getShipmentId()),
                            document.getSizeBytes(), document.getCreatedAt()))
                    .toList();
        });
    }

    @Override
    @PreAuthorize(Role.HAS_WAREHOUSE)
    public PdfFile download(String documentPublicId) {
        return file(documentRepository.findByPublicId(documentPublicId)
                .orElseThrow(() -> NotFoundException.of("Document", documentPublicId)));
    }

    private static CustomerOrder requireInvoiceable(CustomerOrder order) {
        if (order.getPaidAt() == null) {
            throw new BusinessRuleException("The invoice is available once the payment is confirmed.");
        }
        return order;
    }

    private Shipment packed(Long orderId) {
        return shipmentRepository.findByOrderIdOrderByIdAsc(orderId).stream()
                .filter(shipment -> shipment.getStatus() == ShipmentStatus.PACKED
                        || shipment.getStatus() == ShipmentStatus.BOOKED)
                .findFirst()
                .orElseThrow(() -> new ConflictException(ErrorCode.SHIPMENT_STATE_CONFLICT,
                        "Pack the parcel before creating its documents."));
    }

    private PdfFile file(OrderDocument document) {
        return new PdfFile(document.getDocumentNumber() + "-" + document.getType().name().toLowerCase(Locale.ROOT)
                + ".pdf", files.read(document.getFileKey()));
    }

    /**
     * Saves the records of stored files, and deletes every file that no saved record uses.
     */
    private <T> T record(List<String> keys, Supplier<T> save, Function<T, List<String>> usedKeys) {
        List<String> used = List.of();
        try {
            T saved = transactions.execute(save);
            used = usedKeys.apply(saved);
            return saved;
        } finally {
            for (String key : keys) {
                if (!used.contains(key)) {
                    deleteQuietly(key);
                }
            }
        }
    }

    private void deleteQuietly(String key) {
        try {
            files.delete(key);
        } catch (RuntimeException ex) {
            log.warn("Could not delete unused file {}", key, ex);
        }
    }

    private record Made(Long orderId, Long shipmentId, Long shipmentVersion, String invoiceNumber, byte[] invoice,
                        String listNumber, byte[] packingList) {
    }
}
