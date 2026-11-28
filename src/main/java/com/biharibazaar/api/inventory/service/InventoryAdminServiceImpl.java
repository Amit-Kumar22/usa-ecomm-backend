package com.biharibazaar.api.inventory.service;

import com.biharibazaar.api.catalog.repository.ProductVariantRepository;
import com.biharibazaar.api.common.csv.CsvSafety;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.common.web.SortWhitelist;
import com.biharibazaar.api.inventory.config.InventoryProperties;
import com.biharibazaar.api.inventory.domain.AdjustmentStatus;
import com.biharibazaar.api.inventory.domain.StockBatch;
import com.biharibazaar.api.inventory.domain.StockMovement;
import com.biharibazaar.api.inventory.domain.VariantInventorySetting;
import com.biharibazaar.api.inventory.domain.Warehouse;
import com.biharibazaar.api.inventory.domain.WarehouseType;
import com.biharibazaar.api.inventory.dto.AdjustmentDecisionRequest;
import com.biharibazaar.api.inventory.dto.AdjustmentResponse;
import com.biharibazaar.api.inventory.dto.BatchFilter;
import com.biharibazaar.api.inventory.dto.BatchResponse;
import com.biharibazaar.api.inventory.dto.MovementFilter;
import com.biharibazaar.api.inventory.dto.MovementResponse;
import com.biharibazaar.api.inventory.dto.StockSummaryResponse;
import com.biharibazaar.api.inventory.dto.ThresholdRequest;
import com.biharibazaar.api.inventory.dto.WarehouseRequest;
import com.biharibazaar.api.inventory.dto.WarehouseResponse;
import com.biharibazaar.api.inventory.repository.InventoryReportRepository;
import com.biharibazaar.api.inventory.repository.StockAdjustmentRepository;
import com.biharibazaar.api.inventory.repository.StockBatchRepository;
import com.biharibazaar.api.inventory.repository.StockMovementRepository;
import com.biharibazaar.api.inventory.repository.VariantInventorySettingRepository;
import com.biharibazaar.api.inventory.repository.WarehouseRepository;
import com.biharibazaar.api.security.CurrentUser;
import com.biharibazaar.api.security.Role;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@PreAuthorize(Role.HAS_ADMIN)
public class InventoryAdminServiceImpl implements InventoryAdminService {

    private static final int EXPORT_PAGE = 500;
    private static final Set<String> MOVEMENT_SORT = java.util.Set.of("occurredAt", "movementType");
    private static final Set<String> BATCH_SORT = java.util.Set.of("expiryDate", "createdAt", "batchNo");

    private final InventoryReportRepository reportRepository;
    private final StockBatchRepository batchRepository;
    private final StockMovementRepository movementRepository;
    private final StockAdjustmentRepository adjustmentRepository;
    private final VariantInventorySettingRepository settingRepository;
    private final WarehouseRepository warehouseRepository;
    private final ProductVariantRepository variantRepository;
    private final StockBatchService batchService;
    private final SellabilityPolicy sellabilityPolicy;
    private final InventoryProperties properties;
    private final InventoryViews views;
    private final VariantDirectory variants;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<StockSummaryResponse> stockBySku(String q, boolean lowStockOnly, int page, int size) {
        LocalDate cutoff = sellabilityPolicy.cutoffDate();
        int threshold = properties.defaultLowStockThreshold();
        List<StockSummaryResponse> rows = reportRepository.stock(q, lowStockOnly, cutoff, threshold, size, (long) page * size)
                .stream().map(InventoryAdminServiceImpl::summary).toList();
        long total = reportRepository.count(q, lowStockOnly, cutoff, threshold);
        return new PageResponse<>(rows, page, size, total, (int) ((total + size - 1) / size));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<BatchResponse> batches(BatchFilter filter, Pageable pageable) {
        SortWhitelist.require(pageable.getSort(), BATCH_SORT);
        Specification<StockBatch> spec = Specification.allOf(
                filter.qcStatus() == null ? null : (root, q, cb) -> cb.equal(root.get("qcStatus"), filter.qcStatus()),
                filter.status() == null ? null : (root, q, cb) -> cb.equal(root.get("status"), filter.status()),
                filter.expiringBefore() == null ? null
                        : (root, q, cb) -> cb.lessThanOrEqualTo(root.get("expiryDate"), filter.expiringBefore()),
                filter.warehouse() == null || filter.warehouse().isBlank() ? null
                        : (root, q, cb) -> cb.equal(root.get("warehouse").get("code"),
                        filter.warehouse().strip().toUpperCase(Locale.ROOT)),
                variantFilter(filter.sku()));
        Page<StockBatch> page = batchRepository.findAll(spec, pageable);
        return new PageResponse<>(views.batches(page.getContent()), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<BatchResponse> nearExpiry(Integer days, int page, int size) {
        int window = days == null ? properties.nearExpiryDays() : days;
        Page<StockBatch> result = batchRepository.findNearExpiry(sellabilityPolicy.today().plusDays(window),
                PageRequest.of(page, size));
        return new PageResponse<>(views.batches(result.getContent()), result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<MovementResponse> movements(MovementFilter filter, Pageable pageable) {
        SortWhitelist.require(pageable.getSort(), MOVEMENT_SORT);
        Page<StockMovement> page = movementRepository.findAll(movementSpec(filter), pageable);
        return new PageResponse<>(movementViews(page.getContent()), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }

    @Override
    @Transactional(readOnly = true)
    public void exportStock(Writer writer) {
        LocalDate cutoff = sellabilityPolicy.cutoffDate();
        int threshold = properties.defaultLowStockThreshold();
        try (CSVPrinter csv = new CSVPrinter(writer, CSVFormat.DEFAULT.builder().setHeader("sku", "product", "variant",
                "on_hand", "reserved", "damaged", "sellable", "low_stock_threshold", "stock_status", "next_expiry").get())) {
            long offset = 0;
            List<InventoryReportRepository.StockRow> rows;
            do {
                rows = reportRepository.stock(null, false, cutoff, threshold, EXPORT_PAGE, offset);
                for (InventoryReportRepository.StockRow row : rows) {
                    StockSummaryResponse s = summary(row);
                    csv.printRecord(safe(s.sku()), safe(s.productName()), safe(s.variantName()), s.onHand(), s.reserved(),
                            s.damaged(), s.sellable(), s.lowStockThreshold(), s.stockStatus(),
                            s.nextExpiry() == null ? "" : s.nextExpiry());
                }
                offset += EXPORT_PAGE;
            } while (rows.size() == EXPORT_PAGE);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public void exportMovements(MovementFilter filter, Writer writer) {
        ZoneId zone = properties.businessTimeZone();
        try (CSVPrinter csv = new CSVPrinter(writer, CSVFormat.DEFAULT.builder().setHeader("occurred_at_utc",
                "occurred_at_" + zone.getId().replace('/', '_').toLowerCase(Locale.ROOT), "type", "sku", "batch_no",
                "warehouse", "quantity", "available_delta", "reserved_delta", "damaged_delta", "available_after",
                "reserved_after", "reference_type", "reference_id", "reason", "actor").get())) {
            int page = 0;
            Page<StockMovement> chunk;
            do {
                chunk = movementRepository.findAll(movementSpec(filter),
                        PageRequest.of(page++, EXPORT_PAGE, Sort.by(Sort.Direction.ASC, "id")));
                for (MovementResponse m : movementViews(chunk.getContent())) {
                    csv.printRecord(m.occurredAt(), m.occurredAt().atZone(zone).toLocalDateTime(), m.type(), safe(m.sku()),
                            safe(m.batchNo()), m.warehouseCode(), m.quantity(), m.availableDelta(), m.reservedDelta(),
                            m.damagedDelta(), m.availableAfter(), m.reservedAfter(), m.referenceType(),
                            safe(m.referenceId()), safe(m.reason()), m.actor());
                }
            } while (chunk.hasNext());
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdjustmentResponse> adjustments(AdjustmentStatus status, Pageable pageable) {
        return PageResponse.of(adjustmentRepository.findByStatus(status, pageable), views::adjustment);
    }

    @Override
    @Transactional
    public AdjustmentResponse approveAdjustment(String adjustmentId, AdjustmentDecisionRequest request) {
        AdjustmentResponse response = views.adjustment(batchService.approveAdjustment(adjustmentId, CurrentUser.publicId(),
                request == null ? null : request.note()));
        log.info("Stock adjustment {} approved by {}", adjustmentId, CurrentUser.publicId());
        return response;
    }

    @Override
    @Transactional
    public AdjustmentResponse rejectAdjustment(String adjustmentId, AdjustmentDecisionRequest request) {
        return views.adjustment(batchService.rejectAdjustment(adjustmentId, CurrentUser.publicId(),
                request == null ? null : request.note()));
    }

    @Override
    @Transactional
    public StockSummaryResponse setLowStockThreshold(String variantId, ThresholdRequest request) {
        Long id = variantRepository.findLiveByPublicId(variantId)
                .orElseThrow(() -> NotFoundException.of("Variant", variantId)).getId();
        VariantInventorySetting setting = settingRepository.findById(id)
                .orElseGet(() -> new VariantInventorySetting(id, request.lowStockThreshold()));
        setting.setLowStockThreshold(request.lowStockThreshold());
        settingRepository.saveAndFlush(setting);
        return summaryForVariant(variants.byIds(List.of(id)).get(id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<WarehouseResponse> warehouses() {
        return warehouseRepository.findAllByOrderByCodeAsc().stream().map(views::warehouse).toList();
    }

    @Override
    @Transactional
    public WarehouseResponse createWarehouse(WarehouseRequest request) {
        if (request.code() == null || request.type() == null) {
            throw ValidationException.ofField(request.code() == null ? "code" : "type", "is required when creating", "Required");
        }
        if (warehouseRepository.existsByCode(request.code())) {
            throw new ConflictException("Warehouse " + request.code() + " already exists.");
        }
        Warehouse warehouse = new Warehouse(request.code(), request.type(), details(request));
        if (request.active() != null) {
            warehouse.setActive(request.active());
        }
        return views.warehouse(warehouseRepository.save(warehouse));
    }

    @Override
    @Transactional
    public WarehouseResponse updateWarehouse(String warehouseId, WarehouseRequest request) {
        Warehouse warehouse = warehouseRepository.findByPublicId(warehouseId)
                .orElseThrow(() -> NotFoundException.of("Warehouse", warehouseId));
        warehouse.update(details(request));
        if (request.active() != null) {
            if (!request.active() && warehouse.getType() == WarehouseType.ORIGIN
                    && warehouseRepository.findByTypeAndActiveTrueOrderByIdAsc(WarehouseType.ORIGIN).size() == 1
                    && warehouse.isActive()) {
                throw new com.biharibazaar.api.common.error.BusinessRuleException(
                        "The last active origin warehouse cannot be deactivated.");
            }
            warehouse.setActive(request.active());
        }
        return views.warehouse(warehouse);
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('WAREHOUSE_STAFF','ADMIN','SUPER_ADMIN')")
    public StockSummaryResponse summaryForVariant(VariantDirectory.VariantInfo variant) {
        return reportRepository.stock(variant.sku(), false, sellabilityPolicy.cutoffDate(),
                        properties.defaultLowStockThreshold(), 50, 0).stream()
                .filter(row -> row.variantId() == variant.id())
                .findFirst()
                .map(InventoryAdminServiceImpl::summary)
                .orElseThrow(() -> NotFoundException.of("SKU", variant.sku()));
    }

    private Specification<StockBatch> variantFilter(String sku) {
        if (sku == null || sku.isBlank()) {
            return null;
        }
        Optional<VariantDirectory.VariantInfo> variant = variants.findBySku(sku);
        Long id = variant.map(VariantDirectory.VariantInfo::id).orElse(-1L);
        return (root, q, cb) -> cb.equal(root.get("variantId"), id);
    }

    private Specification<StockMovement> movementSpec(MovementFilter f) {
        Long batchId = null;
        if (f.batchId() != null && !f.batchId().isBlank()) {
            batchId = batchRepository.findByPublicId(f.batchId()).map(StockBatch::getId).orElse(-1L);
        }
        Long variantId = null;
        if (f.sku() != null && !f.sku().isBlank()) {
            variantId = variants.findBySku(f.sku()).map(VariantDirectory.VariantInfo::id).orElse(-1L);
        }
        Long batch = batchId;
        Long variant = variantId;
        return Specification.allOf(
                batch == null ? null : (root, q, cb) -> cb.equal(root.get("batchId"), batch),
                variant == null ? null : (root, q, cb) -> cb.equal(root.get("variantId"), variant),
                f.type() == null ? null : (root, q, cb) -> cb.equal(root.get("movementType"), f.type()),
                f.referenceType() == null ? null : (root, q, cb) -> cb.equal(root.get("referenceType"), f.referenceType()),
                f.referenceId() == null || f.referenceId().isBlank() ? null
                        : (root, q, cb) -> cb.equal(root.get("referenceId"), f.referenceId().strip()),
                f.from() == null ? null : (root, q, cb) -> cb.greaterThanOrEqualTo(root.get("occurredAt"), f.from()),
                f.to() == null ? null : (root, q, cb) -> cb.lessThan(root.get("occurredAt"), f.to()));
    }

    private List<MovementResponse> movementViews(List<StockMovement> movements) {
        Map<Long, StockBatch> batches = batchRepository.findAllById(movements.stream().map(StockMovement::getBatchId)
                .distinct().toList()).stream().collect(Collectors.toMap(StockBatch::getId, Function.identity()));
        Map<Long, String> codes = warehouseRepository.findAll().stream()
                .collect(Collectors.toMap(Warehouse::getId, Warehouse::getCode));
        return views.movements(movements, batches, codes);
    }

    private static Warehouse.WarehouseDetails details(WarehouseRequest r) {
        try {
            ZoneId.of(r.timeZone());
        } catch (java.time.DateTimeException ex) {
            throw ValidationException.ofField("timeZone", "must be an IANA time zone such as Asia/Kolkata", "TimeZone");
        }
        return new Warehouse.WarehouseDetails(r.name().strip(), r.addressLine1(), r.addressLine2(), r.city(), r.region(),
                r.postalCode(), r.countryCode(), r.timeZone(), r.contactName(), r.contactPhone(), r.contactEmail());
    }

    private static StockSummaryResponse summary(InventoryReportRepository.StockRow row) {
        return new StockSummaryResponse(row.variantPublicId(), row.sku(), row.productName(), row.variantName(), row.onHand(),
                row.reserved(), row.damaged(), row.sellable(), row.lowStockThreshold(),
                BatchStockAvailabilityService.classify(row.sellable(), row.lowStockThreshold()), row.nextExpiry());
    }

    private static String safe(String value) {
        return CsvSafety.neutralize(value);
    }
}
