package com.biharibazaar.api.inventory.service;

import com.biharibazaar.api.inventory.domain.MovementType;
import com.biharibazaar.api.inventory.domain.ReferenceType;
import com.biharibazaar.api.inventory.domain.StockBatch;
import com.biharibazaar.api.inventory.domain.StockMovement;
import com.biharibazaar.api.inventory.repository.StockMovementRepository;
import com.biharibazaar.api.common.error.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/**
 * The only way batch quantities change: applies the deltas to a (locked) batch and appends the
 * matching ledger row in the same transaction, so the ledger always explains the balances.
 */
@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY, noRollbackFor = ApiException.class)
public class StockLedger {

    private final StockMovementRepository movementRepository;
    private final Clock clock;

    public StockMovement post(StockBatch batch, MovementType type, int quantity, int availableDelta, int reservedDelta,
                              int damagedDelta, ReferenceType referenceType, String referenceId, String reason) {
        StockBatch.Deltas deltas = batch.apply(availableDelta, reservedDelta, damagedDelta);
        return movementRepository.save(new StockMovement(type, batch, quantity, deltas, referenceType, referenceId, reason,
                Instant.now(clock)));
    }

    /**
     * Records the opening RECEIPT of a new batch, whose quantities are already set.
     */
    public StockMovement postReceipt(StockBatch batch, String goodsReceiptNumber) {
        StockBatch.Deltas deltas = new StockBatch.Deltas(batch.getQtyAvailable(), 0, 0, batch.getQtyAvailable(),
                batch.getQtyReserved());
        return movementRepository.save(new StockMovement(MovementType.RECEIPT, batch, batch.getQtyReceived(), deltas,
                ReferenceType.GOODS_RECEIPT, goodsReceiptNumber, null, Instant.now(clock)));
    }
}
