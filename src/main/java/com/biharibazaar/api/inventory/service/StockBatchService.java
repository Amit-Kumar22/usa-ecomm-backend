package com.biharibazaar.api.inventory.service;

import com.biharibazaar.api.common.error.ApiException;
import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.common.outbox.OutboxPublisher;
import com.biharibazaar.api.inventory.config.InventoryProperties;
import com.biharibazaar.api.inventory.domain.BatchStatus;
import com.biharibazaar.api.inventory.domain.MovementType;
import com.biharibazaar.api.inventory.domain.QcStatus;
import com.biharibazaar.api.inventory.domain.ReferenceType;
import com.biharibazaar.api.inventory.domain.StockAdjustment;
import com.biharibazaar.api.inventory.domain.StockBatch;
import com.biharibazaar.api.inventory.domain.Warehouse;
import com.biharibazaar.api.inventory.event.VariantRestockedEvent;
import com.biharibazaar.api.inventory.repository.StockAdjustmentRepository;
import com.biharibazaar.api.inventory.repository.StockBatchRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/**
 * Batch-level stock operations. Every quantity change locks the batch row first and goes through the
 * {@link StockLedger}. Runs inside the caller's transaction.
 */
@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY, noRollbackFor = ApiException.class)
public class StockBatchService {

    private final StockBatchRepository batchRepository;
    private final StockAdjustmentRepository adjustmentRepository;
    private final StockLedger ledger;
    private final SellabilityPolicy sellabilityPolicy;
    private final InventoryProperties properties;
    private final OutboxPublisher outbox;
    private final Clock clock;

    /**
     * Creates a QC-pending batch from a goods receipt line and records the RECEIPT movement.
     */
    public StockBatch receive(Warehouse warehouse, Long variantId, StockBatch.Receipt receipt, String grnNumber) {
        if (receipt.expiryDate() != null && receipt.expiryDate().isBefore(sellabilityPolicy.today())) {
            throw new BusinessRuleException("Batch " + receipt.batchNo() + " is already past its expiry date.");
        }
        if (batchRepository.existsByWarehouseIdAndVariantIdAndBatchNo(warehouse.getId(), variantId, receipt.batchNo())) {
            throw new ConflictException(ErrorCode.BATCH_ALREADY_EXISTS, "Batch " + receipt.batchNo()
                    + " already exists for this SKU in " + warehouse.getCode() + "; use a distinct batch number.");
        }
        StockBatch batch = batchRepository.save(new StockBatch(warehouse, variantId, receipt));
        ledger.postReceipt(batch, grnNumber);
        return batch;
    }

    /**
     * PASSED makes the batch sellable (subject to shelf life). FAILED writes the whole quantity off as damaged.
     */
    public StockBatch recordQc(String batchPublicId, QcStatus result, String notes, String actor) {
        StockBatch batch = lock(batchPublicId);
        batch.recordQc(result, notes, actor, Instant.now(clock));
        if (result == QcStatus.PASSED && batch.getQtyAvailable() > 0) {
            restocked(batch);
        }
        if (result == QcStatus.FAILED && batch.getQtyAvailable() > 0) {
            int quantity = batch.getQtyAvailable();
            ledger.post(batch, MovementType.DAMAGE, quantity, -quantity, 0, quantity, ReferenceType.QUALITY_CHECK,
                    batch.getPublicId(), notes == null ? "QC failed" : "QC failed: " + notes);
        }
        return batch;
    }

    /**
     * Removes damaged or expired units from available stock. Reserved units cannot be written off;
     * release the reservation first.
     */
    public StockBatch writeOff(String batchPublicId, MovementType type, int quantity, String reason) {
        if (type != MovementType.DAMAGE && type != MovementType.EXPIRED) {
            throw new BusinessRuleException("Write-off type must be DAMAGE or EXPIRED.");
        }
        StockBatch batch = lock(batchPublicId);
        if (quantity > batch.free()) {
            throw new BusinessRuleException(ErrorCode.INSUFFICIENT_STOCK, "Only " + batch.free()
                    + " unreserved unit(s) in batch " + batch.getBatchNo() + " can be written off.");
        }
        int damagedDelta = type == MovementType.DAMAGE ? quantity : 0;
        ledger.post(batch, type, quantity, -quantity, 0, damagedDelta, ReferenceType.WRITE_OFF, batch.getPublicId(), reason);
        return batch;
    }

    /**
     * Requests a count correction. Applied immediately unless its value exceeds the approval threshold.
     */
    public StockAdjustment requestAdjustment(String batchPublicId, int quantityDelta, String reason, String requestedBy) {
        if (quantityDelta == 0) {
            throw new BusinessRuleException("The adjustment quantity must not be zero.");
        }
        StockBatch batch = lock(batchPublicId);
        long thresholdMinor = Money.ofMajor(properties.adjustmentApprovalThresholdInr(), "INR").amountMinor();
        long valueMinor = Math.multiplyExact((long) Math.abs(quantityDelta), batch.getUnitCostMinor());
        boolean needsApproval = valueMinor > thresholdMinor;
        if (!needsApproval) {
            checkApplicable(batch, quantityDelta);
        }
        StockAdjustment adjustment = adjustmentRepository.save(
                new StockAdjustment(batch, quantityDelta, reason, requestedBy, needsApproval));
        if (!needsApproval) {
            applyAdjustment(batch, adjustment);
        }
        return adjustment;
    }

    public StockAdjustment approveAdjustment(String adjustmentPublicId, String approver, String note) {
        StockAdjustment adjustment = adjustmentRepository.findByPublicIdForUpdate(adjustmentPublicId)
                .orElseThrow(() -> NotFoundException.of("Stock adjustment", adjustmentPublicId));
        StockBatch batch = lock(adjustment.getBatch().getPublicId());
        adjustment.approve(approver, note, Instant.now(clock));
        checkApplicable(batch, adjustment.getQuantityDelta());
        applyAdjustment(batch, adjustment);
        return adjustment;
    }

    public StockAdjustment rejectAdjustment(String adjustmentPublicId, String approver, String note) {
        StockAdjustment adjustment = adjustmentRepository.findByPublicIdForUpdate(adjustmentPublicId)
                .orElseThrow(() -> NotFoundException.of("Stock adjustment", adjustmentPublicId));
        adjustment.reject(approver, note, Instant.now(clock));
        return adjustment;
    }

    /**
     * Marks a batch EXPIRED (daily job). Unreserved units are written off with an EXPIRED movement;
     * reserved units stay until their reservation is released or shipped.
     */
    public void expire(Long batchId) {
        batchRepository.findAllByIdForUpdate(java.util.List.of(batchId)).stream()
                .filter(batch -> batch.getStatus() == BatchStatus.ACTIVE)
                .forEach(batch -> {
                    batch.markExpired();
                    int free = batch.free();
                    if (free > 0 && batch.getQcStatus() != QcStatus.FAILED) {
                        ledger.post(batch, MovementType.EXPIRED, free, -free, 0, 0, ReferenceType.SYSTEM,
                                batch.getPublicId(), "Expired on " + batch.getExpiryDate());
                    }
                });
    }

    private void applyAdjustment(StockBatch batch, StockAdjustment adjustment) {
        int delta = adjustment.getQuantityDelta();
        ledger.post(batch, MovementType.ADJUSTMENT, Math.abs(delta), delta, 0, 0, ReferenceType.ADJUSTMENT,
                adjustment.getPublicId(), adjustment.getReason());
        if (delta > 0 && batch.getQcStatus() == QcStatus.PASSED) {
            restocked(batch);
        }
    }

    private void restocked(StockBatch batch) {
        outbox.publish(String.valueOf(batch.getVariantId()), new VariantRestockedEvent(batch.getVariantId()));
    }

    private static void checkApplicable(StockBatch batch, int delta) {
        if (delta < 0 && -delta > batch.free()) {
            throw new BusinessRuleException(ErrorCode.INSUFFICIENT_STOCK, "Batch " + batch.getBatchNo() + " has only "
                    + batch.free() + " unreserved unit(s); cannot reduce by " + (-delta) + ".");
        }
        if (batch.getQcStatus() == QcStatus.FAILED) {
            throw new BusinessRuleException("Batch " + batch.getBatchNo() + " failed QC and cannot be adjusted.");
        }
    }

    private StockBatch lock(String batchPublicId) {
        return batchRepository.findByPublicIdForUpdate(batchPublicId)
                .orElseThrow(() -> NotFoundException.of("Batch", batchPublicId));
    }
}
