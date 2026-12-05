package com.biharibazaar.api.inventory.service;

import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.inventory.domain.InventoryReservation;
import com.biharibazaar.api.inventory.domain.MovementType;
import com.biharibazaar.api.inventory.domain.ReferenceType;
import com.biharibazaar.api.inventory.domain.ReservationStatus;
import com.biharibazaar.api.inventory.domain.StockBatch;
import com.biharibazaar.api.inventory.repository.InventoryReservationRepository;
import com.biharibazaar.api.inventory.repository.StockBatchRepository;
import com.biharibazaar.api.inventory.service.allocation.FefoAllocator;
import com.biharibazaar.api.settings.service.StoreSettingsProvider;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Concurrency: every operation locks the affected batch rows with SELECT ... FOR UPDATE, always in
 * ascending variant/batch order to avoid lock-order deadlocks, and runs at READ COMMITTED so MySQL
 * takes record locks rather than gap locks. A lock timeout or deadlock is retried a few times.
 * Together with the CHECK (qty_reserved <= qty_available) constraint this makes overselling impossible.
 */
@Slf4j
@Service
public class InventoryReservationServiceImpl implements InventoryReservationService {

    private static final int MAX_ATTEMPTS = 3;
    private static final int EXPIRY_BATCH_SIZE = 200;
    private static final Set<ReservationStatus> OPEN = EnumSet.of(ReservationStatus.ACTIVE, ReservationStatus.CONFIRMED);

    private final StockBatchRepository batchRepository;
    private final InventoryReservationRepository reservationRepository;
    private final StockLedger ledger;
    private final SellabilityPolicy sellabilityPolicy;
    private final StoreSettingsProvider storeSettings;
    private final Clock clock;
    private final TransactionTemplate transactions;

    public InventoryReservationServiceImpl(StockBatchRepository batchRepository,
                                           InventoryReservationRepository reservationRepository, StockLedger ledger,
                                           SellabilityPolicy sellabilityPolicy, StoreSettingsProvider storeSettings,
                                           Clock clock, PlatformTransactionManager transactionManager) {
        this.batchRepository = batchRepository;
        this.reservationRepository = reservationRepository;
        this.ledger = ledger;
        this.sellabilityPolicy = sellabilityPolicy;
        this.storeSettings = storeSettings;
        this.clock = clock;
        this.transactions = new TransactionTemplate(transactionManager);
        this.transactions.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    @Override
    public ReservationResult reserve(String orderReference, List<ReservationLine> lines) {
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("At least one line is required");
        }
        return withRetry(() -> transactions.execute(status -> doReserve(orderReference, lines)));
    }

    @Override
    public boolean confirm(String orderReference) {
        return withRetry(() -> transactions.execute(status -> {
            List<InventoryReservation> held = open(orderReference);
            held.stream().filter(r -> r.getStatus() == ReservationStatus.ACTIVE).forEach(InventoryReservation::confirm);
            return !held.isEmpty();
        }));
    }

    @Override
    public void resumeExpiry(String orderReference, Instant expiresAt) {
        withRetry(() -> transactions.execute(status -> {
            open(orderReference).stream().filter(r -> r.getStatus() == ReservationStatus.CONFIRMED)
                    .forEach(r -> r.resumeExpiry(expiresAt));
            return null;
        }));
    }

    @Override
    public List<ReservationResult.Allocation> allocations(String orderReference) {
        return transactions.execute(status -> result(orderReference, open(orderReference)).allocations());
    }

    @Override
    public void release(String orderReference, String reason) {
        withRetry(() -> transactions.execute(status -> {
            close(orderReference, ReservationStatus.RELEASED, reason);
            return null;
        }));
    }

    @Override
    public void consume(String orderReference) {
        withRetry(() -> transactions.execute(status -> {
            List<InventoryReservation> reservations = open(orderReference);
            Map<Long, StockBatch> batches = lockBatches(reservations);
            Instant now = Instant.now(clock);
            for (InventoryReservation reservation : reservations) {
                StockBatch batch = batches.get(reservation.getBatchId());
                ledger.post(batch, MovementType.SHIP, reservation.getQuantity(), -reservation.getQuantity(),
                        -reservation.getQuantity(), 0, ReferenceType.ORDER, orderReference, null);
                reservation.close(ReservationStatus.CONSUMED, "Shipped", now);
            }
            return null;
        }));
    }

    @Override
    public int releaseExpired(Instant now) {
        int released = 0;
        List<String> expired;
        do {
            expired = reservationRepository.findExpiredOrderReferences(now, PageRequest.of(0, EXPIRY_BATCH_SIZE));
            for (String orderReference : expired) {
                withRetry(() -> transactions.execute(status -> {
                    close(orderReference, ReservationStatus.EXPIRED, "Reservation expired");
                    return null;
                }));
                released++;
            }
        } while (expired.size() == EXPIRY_BATCH_SIZE);
        if (released > 0) {
            log.info("Released expired stock reservations for {} order(s)", released);
        }
        return released;
    }

    private ReservationResult doReserve(String orderReference, List<ReservationLine> lines) {
        List<InventoryReservation> existing = open(orderReference);
        if (!existing.isEmpty()) {
            requireSameLines(orderReference, existing, lines);
            return result(orderReference, existing);
        }
        Map<Long, Integer> quantities = new TreeMap<>();
        lines.forEach(line -> quantities.merge(line.variantId(), line.quantity(), Integer::sum));

        Instant expiresAt = Instant.now(clock).plus(storeSettings.current().reservationTtl());
        List<InventoryReservation> created = new ArrayList<>();
        for (Map.Entry<Long, Integer> entry : quantities.entrySet()) {
            Long variantId = entry.getKey();
            int quantity = entry.getValue();
            List<StockBatch> batches = batchRepository.findSellableForUpdate(variantId, sellabilityPolicy.cutoffDate());
            Map<Long, StockBatch> byId = batches.stream().collect(Collectors.toMap(StockBatch::getId, b -> b));
            List<FefoAllocator.Candidate> candidates = batches.stream()
                    .map(b -> new FefoAllocator.Candidate(b.getId(), b.free(), b.getExpiryDate())).toList();
            List<FefoAllocator.Allocation> allocations = FefoAllocator.allocate(candidates, quantity)
                    .orElseThrow(() -> new InsufficientStockException(variantId, quantity, FefoAllocator.total(candidates)));
            for (FefoAllocator.Allocation allocation : allocations) {
                StockBatch batch = byId.get(allocation.batchId());
                ledger.post(batch, MovementType.RESERVE, allocation.quantity(), 0, allocation.quantity(), 0,
                        ReferenceType.ORDER, orderReference, null);
                created.add(reservationRepository.save(
                        new InventoryReservation(orderReference, batch, allocation.quantity(), expiresAt)));
            }
        }
        return result(orderReference, created);
    }

    private void close(String orderReference, ReservationStatus finalStatus, String reason) {
        List<InventoryReservation> reservations = open(orderReference);
        if (finalStatus == ReservationStatus.EXPIRED) {
            Instant now = Instant.now(clock);
            reservations = reservations.stream()
                    .filter(r -> r.getStatus() == ReservationStatus.ACTIVE && r.getExpiresAt() != null
                            && !r.getExpiresAt().isAfter(now))
                    .toList();
        }
        Map<Long, StockBatch> batches = lockBatches(reservations);
        Instant now = Instant.now(clock);
        for (InventoryReservation reservation : reservations) {
            ledger.post(batches.get(reservation.getBatchId()), MovementType.RELEASE, reservation.getQuantity(), 0,
                    -reservation.getQuantity(), 0, ReferenceType.ORDER, orderReference, reason);
            reservation.close(finalStatus, reason, now);
        }
    }

    private List<InventoryReservation> open(String orderReference) {
        return reservationRepository.findByOrderReferenceAndStatusInOrderByIdAsc(orderReference, OPEN);
    }

    private Map<Long, StockBatch> lockBatches(List<InventoryReservation> reservations) {
        if (reservations.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = reservations.stream().map(InventoryReservation::getBatchId).distinct().sorted().toList();
        Map<Long, StockBatch> batches = new HashMap<>();
        batchRepository.findAllByIdForUpdate(ids).forEach(batch -> batches.put(batch.getId(), batch));
        return batches;
    }

    private static void requireSameLines(String orderReference, List<InventoryReservation> existing,
                                         List<ReservationLine> lines) {
        Map<Long, Integer> held = existing.stream()
                .collect(Collectors.toMap(InventoryReservation::getVariantId, InventoryReservation::getQuantity, Integer::sum));
        Map<Long, Integer> requested = lines.stream()
                .collect(Collectors.toMap(ReservationLine::variantId, ReservationLine::quantity, Integer::sum));
        if (!held.equals(requested)) {
            throw new ConflictException("Order " + orderReference + " already holds a different reservation; release it first.");
        }
    }

    private ReservationResult result(String orderReference, List<InventoryReservation> reservations) {
        Map<Long, String> batchNumbers = batchRepository.findAllById(
                        reservations.stream().map(InventoryReservation::getBatchId).distinct().toList()).stream()
                .collect(Collectors.toMap(StockBatch::getId, StockBatch::getBatchNo));
        Instant expiresAt = reservations.stream().map(InventoryReservation::getExpiresAt)
                .filter(java.util.Objects::nonNull).min(Comparator.naturalOrder()).orElse(null);
        List<ReservationResult.Allocation> allocations = reservations.stream()
                .map(r -> new ReservationResult.Allocation(r.getVariantId(), r.getBatchId(), batchNumbers.get(r.getBatchId()),
                        r.getQuantity()))
                .toList();
        return new ReservationResult(orderReference, expiresAt, allocations);
    }

    /**
     * Retries only when this call owns its transaction. Inside a caller's transaction a deadlock has
     * already rolled back the caller's work, so the caller must retry the whole unit.
     */
    private <T> T withRetry(Supplier<T> action) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            return action.get();
        }
        for (int attempt = 1; ; attempt++) {
            try {
                return action.get();
            } catch (PessimisticLockingFailureException ex) {
                if (attempt >= MAX_ATTEMPTS) {
                    throw ex;
                }
                log.warn("Stock lock contention (attempt {} of {}): {}", attempt, MAX_ATTEMPTS, ex.getMessage());
            }
        }
    }
}
