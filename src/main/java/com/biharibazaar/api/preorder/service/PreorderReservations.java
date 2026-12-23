package com.biharibazaar.api.preorder.service;

import com.biharibazaar.api.inventory.config.InventoryProperties;
import com.biharibazaar.api.inventory.service.BatchStockAvailabilityService;
import com.biharibazaar.api.inventory.service.InventoryReservationService;
import com.biharibazaar.api.inventory.service.InventoryReservationServiceImpl;
import com.biharibazaar.api.inventory.service.ReservationLine;
import com.biharibazaar.api.inventory.service.ReservationResult;
import com.biharibazaar.api.preorder.domain.PreorderHold;
import com.biharibazaar.api.preorder.repository.PreorderHoldRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Stock holds with pre-orders. A line whose variant has no sellable stock but an open pre-order becomes a
 * {@link PreorderHold} instead of a batch hold; everything else goes to the batch reservations unchanged.
 */
@Slf4j
@Primary
@Service
@RequiredArgsConstructor
public class PreorderReservations implements InventoryReservationService {

    private final InventoryReservationServiceImpl stock;
    private final BatchStockAvailabilityService availability;
    private final PreorderCapacity capacity;
    private final PreorderHoldRepository holds;
    private final InventoryProperties properties;
    private final TransactionTemplate transactions;
    private final Clock clock;

    @Override
    public ReservationResult reserve(String orderReference, List<ReservationLine> lines) {
        return transactions.execute(status -> {
            if (holds.findByOrderReference(orderReference).stream().anyMatch(PreorderHold::isOpen)) {
                // Called again for the same order: the split was already made.
                List<ReservationLine> stockLines = stockLines(orderReference, lines);
                return stockLines.isEmpty() ? new ReservationResult(orderReference, expiry(), List.of())
                        : stock.reserve(orderReference, stockLines);
            }
            Map<Long, Long> inStock = availability.sellableQuantities(lines.stream().map(ReservationLine::variantId).toList());
            Map<Long, Long> open = capacity.remaining(lines.stream()
                    .filter(l -> inStock.getOrDefault(l.variantId(), 0L) <= 0).map(ReservationLine::variantId).toList());
            List<ReservationLine> stockLines = new ArrayList<>();
            Instant now = Instant.now(clock);
            for (ReservationLine line : lines) {
                if (open.containsKey(line.variantId()) && capacity.lockAndRemaining(line.variantId()) >= line.quantity()) {
                    holds.save(new PreorderHold(orderReference, line.variantId(), line.quantity(), now));
                } else {
                    stockLines.add(line);
                }
            }
            if (stockLines.size() < lines.size()) {
                log.info("Order {} has {} pre-order line(s)", orderReference, lines.size() - stockLines.size());
            }
            return stockLines.isEmpty() ? new ReservationResult(orderReference, expiry(), List.of())
                    : stock.reserve(orderReference, stockLines);
        });
    }

    @Override
    public boolean confirm(String orderReference) {
        boolean stockHeld = stock.confirm(orderReference);
        Boolean preordered = transactions.execute(status -> {
            Instant now = Instant.now(clock);
            List<PreorderHold> found = holds.findByOrderReferenceForUpdate(orderReference);
            found.forEach(h -> h.confirm(now));
            return found.stream().anyMatch(h -> h.isOpen());
        });
        return stockHeld || Boolean.TRUE.equals(preordered);
    }

    @Override
    public void resumeExpiry(String orderReference, Instant expiresAt) {
        stock.resumeExpiry(orderReference, expiresAt);
    }

    @Override
    public List<ReservationResult.Allocation> allocations(String orderReference) {
        return stock.allocations(orderReference);
    }

    @Override
    public void release(String orderReference, String reason) {
        stock.release(orderReference, reason);
        transactions.executeWithoutResult(status -> {
            Instant now = Instant.now(clock);
            holds.findByOrderReferenceForUpdate(orderReference).stream().filter(PreorderHold::isOpen)
                    .forEach(h -> h.release(reason, now));
        });
    }

    @Override
    public void consume(String orderReference) {
        stock.consume(orderReference);
    }

    @Override
    public int releaseExpired(Instant now) {
        return stock.releaseExpired(now);
    }

    private List<ReservationLine> stockLines(String orderReference, List<ReservationLine> lines) {
        Map<Long, Integer> preordered = new java.util.HashMap<>();
        holds.findByOrderReference(orderReference).stream().filter(PreorderHold::isOpen).forEach(h -> preordered.merge(h.getVariantId(), h.getQuantity(), Integer::sum));
        List<ReservationLine> result = new ArrayList<>();
        for (ReservationLine line : lines) {
            int left = line.quantity() - preordered.getOrDefault(line.variantId(), 0);
            if (left > 0) {
                result.add(new ReservationLine(line.variantId(), left));
            }
        }
        return result;
    }

    private Instant expiry() {
        return Instant.now(clock).plus(properties.reservationTtl());
    }
}
