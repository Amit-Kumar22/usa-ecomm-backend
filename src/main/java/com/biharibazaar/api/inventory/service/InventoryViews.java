package com.biharibazaar.api.inventory.service;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.inventory.domain.StockAdjustment;
import com.biharibazaar.api.inventory.domain.StockBatch;
import com.biharibazaar.api.inventory.domain.StockMovement;
import com.biharibazaar.api.inventory.domain.Warehouse;
import com.biharibazaar.api.inventory.dto.AdjustmentResponse;
import com.biharibazaar.api.inventory.dto.BatchResponse;
import com.biharibazaar.api.inventory.dto.MovementResponse;
import com.biharibazaar.api.inventory.dto.WarehouseResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

/**
 * Entity-to-DTO mapping for inventory, enriching variant ids with catalog names.
 */
@Component
@RequiredArgsConstructor
public class InventoryViews {

    private static final String INR = "INR";

    private final VariantDirectory variants;
    private final SellabilityPolicy sellabilityPolicy;

    public List<BatchResponse> batches(List<StockBatch> batches) {
        Map<Long, VariantDirectory.VariantInfo> info = variants.byIds(batches.stream().map(StockBatch::getVariantId)
                .distinct().toList());
        LocalDate today = sellabilityPolicy.today();
        LocalDate cutoff = sellabilityPolicy.cutoffDate();
        return batches.stream().map(batch -> batch(batch, info.get(batch.getVariantId()), today, cutoff)).toList();
    }

    public BatchResponse batch(StockBatch batch) {
        return batches(List.of(batch)).getFirst();
    }

    public List<MovementResponse> movements(List<StockMovement> movements, Map<Long, StockBatch> batchesById,
                                            Map<Long, String> warehouseCodes) {
        Map<Long, VariantDirectory.VariantInfo> info = variants.byIds(movements.stream().map(StockMovement::getVariantId)
                .distinct().toList());
        return movements.stream().map(m -> {
            StockBatch batch = batchesById.get(m.getBatchId());
            VariantDirectory.VariantInfo v = info.get(m.getVariantId());
            return new MovementResponse(m.getPublicId(), m.getMovementType(), v == null ? null : v.sku(),
                    batch == null ? null : batch.getPublicId(), batch == null ? null : batch.getBatchNo(),
                    warehouseCodes.get(m.getWarehouseId()), m.getQuantity(), m.getAvailableDelta(), m.getReservedDelta(),
                    m.getDamagedDelta(), m.getAvailableAfter(), m.getReservedAfter(), m.getReferenceType(),
                    m.getReferenceId(), m.getReason(), m.getCreatedBy(), m.getOccurredAt());
        }).toList();
    }

    public AdjustmentResponse adjustment(StockAdjustment adjustment) {
        StockBatch batch = adjustment.getBatch();
        VariantDirectory.VariantInfo v = variants.byIds(List.of(batch.getVariantId())).get(batch.getVariantId());
        return new AdjustmentResponse(adjustment.getPublicId(), batch.getPublicId(), batch.getBatchNo(),
                v == null ? null : v.sku(), adjustment.getQuantityDelta(),
                MoneyResponse.of(Money.ofMinor(adjustment.getValueMinor(), INR)), adjustment.getReason(),
                adjustment.getStatus(), adjustment.getRequestedBy(), adjustment.getDecidedBy(), adjustment.getDecidedAt(),
                adjustment.getDecisionNote(), adjustment.getCreatedAt());
    }

    public WarehouseResponse warehouse(Warehouse w) {
        return new WarehouseResponse(w.getPublicId(), w.getCode(), w.getName(), w.getType(), w.getAddressLine1(),
                w.getAddressLine2(), w.getCity(), w.getRegion(), w.getPostalCode(), w.getCountryCode(), w.getTimeZone(),
                w.getContactName(), w.getContactPhone(), w.getContactEmail(), w.isActive());
    }

    private static BatchResponse batch(StockBatch b, VariantDirectory.VariantInfo v, LocalDate today, LocalDate cutoff) {
        return new BatchResponse(b.getPublicId(), b.getBatchNo(), v == null ? null : v.publicId(), v == null ? null : v.sku(),
                v == null ? null : v.productName(), v == null ? null : v.variantName(), b.getWarehouse().getCode(),
                b.getManufacturingDate(), b.getExpiryDate(),
                b.getExpiryDate() == null ? null : ChronoUnit.DAYS.between(today, b.getExpiryDate()),
                b.getQtyReceived(), b.getQtyAvailable(), b.getQtyReserved(), b.getQtyDamaged(), b.free(),
                b.isSellable(cutoff), MoneyResponse.of(Money.ofMinor(b.getUnitCostMinor(), INR)), b.getQcStatus(),
                b.getQcNotes(), b.getQcCheckedAt(), b.getStatus(), b.getCreatedAt());
    }
}
