package com.biharibazaar.api.procurement.service;

import com.biharibazaar.api.catalog.domain.ProductVariant;
import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.catalog.repository.ProductVariantRepository;
import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.FieldErrorItem;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.common.sequence.DocumentNumberService;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.common.web.SortWhitelist;
import com.biharibazaar.api.inventory.domain.Warehouse;
import com.biharibazaar.api.inventory.domain.WarehouseType;
import com.biharibazaar.api.inventory.repository.WarehouseRepository;
import com.biharibazaar.api.procurement.domain.PurchaseOrder;
import com.biharibazaar.api.procurement.domain.Supplier;
import com.biharibazaar.api.procurement.dto.CancelRequest;
import com.biharibazaar.api.procurement.dto.PurchaseOrderFilter;
import com.biharibazaar.api.procurement.dto.PurchaseOrderRequest;
import com.biharibazaar.api.procurement.dto.PurchaseOrderResponse;
import com.biharibazaar.api.procurement.repository.GoodsReceiptRepository;
import com.biharibazaar.api.procurement.repository.PurchaseOrderRepository;
import com.biharibazaar.api.procurement.repository.SupplierRepository;
import com.biharibazaar.api.security.Role;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class PurchaseOrderServiceImpl implements PurchaseOrderService {

    private static final Set<String> SORTABLE = Set.of("createdAt", "expectedDate", "poNumber", "status");

    private final PurchaseOrderRepository repository;
    private final SupplierRepository supplierRepository;
    private final WarehouseRepository warehouseRepository;
    private final ProductVariantRepository variantRepository;
    private final GoodsReceiptRepository receiptRepository;
    private final DocumentNumberService documentNumbers;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN','WAREHOUSE_STAFF')")
    public PageResponse<PurchaseOrderResponse> search(PurchaseOrderFilter filter, Pageable pageable) {
        SortWhitelist.require(pageable.getSort(), SORTABLE);
        Specification<PurchaseOrder> spec = Specification.allOf(
                filter.status() == null ? null : (root, q, cb) -> cb.equal(root.get("status"), filter.status()),
                filter.supplierId() == null || filter.supplierId().isBlank() ? null
                        : (root, q, cb) -> cb.equal(root.get("supplier").get("publicId"), filter.supplierId()),
                filter.q() == null || filter.q().isBlank() ? null
                        : (root, q, cb) -> cb.like(root.get("poNumber"),
                        "%" + filter.q().strip().toUpperCase(Locale.ROOT) + "%"));
        return PageResponse.of(repository.findAll(spec, pageable), this::response);
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN','WAREHOUSE_STAFF')")
    public PurchaseOrderResponse get(String purchaseOrderId) {
        return response(require(purchaseOrderId));
    }

    @Override
    @Transactional
    @PreAuthorize(Role.HAS_ADMIN)
    public PurchaseOrderResponse create(PurchaseOrderRequest request) {
        Supplier supplier = supplier(request.supplierId());
        PurchaseOrder po = new PurchaseOrder(documentNumbers.next(DocumentNumberService.DocumentType.PURCHASE_ORDER),
                supplier, warehouse(request.warehouse()));
        po.updateDraft(supplier, po.getWarehouse(), request.expectedDate(), request.notes(), lines(request));
        repository.save(po);
        log.info("Purchase order {} created for supplier {}", po.getPoNumber(), supplier.getCode());
        return response(po);
    }

    @Override
    @Transactional
    @PreAuthorize(Role.HAS_ADMIN)
    public PurchaseOrderResponse update(String purchaseOrderId, PurchaseOrderRequest request) {
        PurchaseOrder po = require(purchaseOrderId);
        po.updateDraft(supplier(request.supplierId()), warehouse(request.warehouse()), request.expectedDate(),
                request.notes(), lines(request));
        repository.flush();
        return response(po);
    }

    @Override
    @Transactional
    @PreAuthorize(Role.HAS_ADMIN)
    public PurchaseOrderResponse send(String purchaseOrderId) {
        PurchaseOrder po = require(purchaseOrderId);
        if (!po.getSupplier().isActive()) {
            throw new BusinessRuleException("Supplier " + po.getSupplier().getCode() + " is inactive.");
        }
        po.send(Instant.now(clock));
        log.info("Purchase order {} sent", po.getPoNumber());
        return response(po);
    }

    @Override
    @Transactional
    @PreAuthorize(Role.HAS_ADMIN)
    public PurchaseOrderResponse cancel(String purchaseOrderId, CancelRequest request) {
        PurchaseOrder po = require(purchaseOrderId);
        po.cancel(request.reason().strip(), Instant.now(clock));
        log.info("Purchase order {} cancelled", po.getPoNumber());
        return response(po);
    }

    private List<PurchaseOrder.Line> lines(PurchaseOrderRequest request) {
        Set<String> seen = new HashSet<>();
        List<FieldErrorItem> errors = new ArrayList<>();
        for (int i = 0; i < request.items().size(); i++) {
            if (!seen.add(request.items().get(i).variantId())) {
                errors.add(new FieldErrorItem("items[" + i + "].variantId", "appears more than once", "Unique"));
            }
        }
        Map<String, ProductVariant> variants = variantRepository.findLiveWithProductByPublicIdIn(seen).stream()
                .collect(Collectors.toMap(ProductVariant::getPublicId, Function.identity()));
        List<PurchaseOrder.Line> lines = new ArrayList<>();
        for (int i = 0; i < request.items().size(); i++) {
            PurchaseOrderRequest.Item item = request.items().get(i);
            ProductVariant variant = variants.get(item.variantId());
            if (variant == null) {
                errors.add(new FieldErrorItem("items[" + i + "].variantId", "Unknown variant", "Exists"));
                continue;
            }
            lines.add(new PurchaseOrder.Line(variant, item.quantity(),
                    Money.ofMajor(item.unitCost(), PurchaseOrder.CURRENCY).amountMinor()));
        }
        if (!errors.isEmpty()) {
            throw new ValidationException("Some purchase order items are invalid.", errors);
        }
        return lines;
    }

    private Supplier supplier(String supplierId) {
        Supplier supplier = supplierRepository.findByPublicIdAndDeletedAtIsNull(supplierId)
                .orElseThrow(() -> ValidationException.ofField("supplierId", "Unknown supplier", "Exists"));
        if (!supplier.isActive()) {
            throw ValidationException.ofField("supplierId", "Supplier is inactive", "Active");
        }
        return supplier;
    }

    private Warehouse warehouse(String code) {
        if (code == null || code.isBlank()) {
            return warehouseRepository.findByTypeAndActiveTrueOrderByIdAsc(WarehouseType.ORIGIN).stream().findFirst()
                    .orElseThrow(() -> new BusinessRuleException("No active origin warehouse is configured."));
        }
        Warehouse warehouse = warehouseRepository.findByCode(code.strip().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> ValidationException.ofField("warehouse", "Unknown warehouse", "Exists"));
        if (!warehouse.isActive()) {
            throw ValidationException.ofField("warehouse", "Warehouse is inactive", "Active");
        }
        return warehouse;
    }

    private PurchaseOrder require(String publicId) {
        return repository.findByPublicId(publicId).orElseThrow(() -> NotFoundException.of("Purchase order", publicId));
    }

    PurchaseOrderResponse response(PurchaseOrder po) {
        List<PurchaseOrderResponse.Item> items = po.getItems().stream().map(item -> new PurchaseOrderResponse.Item(
                item.getPublicId(), item.getVariant().getPublicId(), item.getVariant().getSku(),
                item.getVariant().getProduct().getName(), item.getVariant().getName(), item.getQtyOrdered(),
                item.getQtyReceived(), item.remaining(), inr(item.getUnitCostMinor()), inr(item.lineTotalMinor()))).toList();
        List<PurchaseOrderResponse.Receipt> receipts = receiptRepository.findByPurchaseOrderOrderByIdAsc(po).stream()
                .map(r -> new PurchaseOrderResponse.Receipt(r.getPublicId(), r.getGrnNumber(), r.getReceivedAt())).toList();
        return new PurchaseOrderResponse(po.getPublicId(), po.getPoNumber(), po.getStatus(), po.getSupplier().getPublicId(),
                po.getSupplier().getName(), po.getWarehouse().getCode(), po.getExpectedDate(), inr(po.getTotalAmountMinor()),
                po.getNotes(), po.getSentAt(), po.getCancelledAt(), po.getCancelReason(), items, receipts, po.getCreatedAt(),
                po.getUpdatedAt());
    }

    private static MoneyResponse inr(long minor) {
        return MoneyResponse.of(Money.ofMinor(minor, PurchaseOrder.CURRENCY));
    }
}
