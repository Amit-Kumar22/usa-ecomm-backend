package com.biharibazaar.api.preorder.service;

import com.biharibazaar.api.inventory.service.InsufficientStockException;
import com.biharibazaar.api.inventory.service.InventoryReservationServiceImpl;
import com.biharibazaar.api.inventory.service.ReservationLine;
import com.biharibazaar.api.inventory.service.ReservationResult;
import com.biharibazaar.api.preorder.domain.PreorderHold;
import com.biharibazaar.api.preorder.domain.PreorderHoldStatus;
import com.biharibazaar.api.preorder.repository.PreorderHoldRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Gives arrived stock to paid pre-orders, oldest first. Each order gets all its units or none; the order's
 * existing batch holds are chosen again together with the new ones.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PreorderAllocator {

    private static final int BATCH = 200;

    private final PreorderHoldRepository holds;
    private final InventoryReservationServiceImpl stock;
    private final TransactionTemplate transactions;
    private final Clock clock;

    /** @return how many orders got their stock */
    public int allocateWaiting() {
        List<PreorderHold> waiting = holds.findByStatus(PreorderHoldStatus.CONFIRMED, PageRequest.of(0, BATCH));
        int done = 0;
        for (String reference : waiting.stream().map(PreorderHold::getOrderReference).distinct().toList()) {
            if (allocate(reference)) {
                done++;
            }
        }
        if (done > 0) {
            log.info("Stock allocated to {} pre-order(s)", done);
        }
        return done;
    }

    boolean allocate(String reference) {
        try {
            return Boolean.TRUE.equals(transactions.execute(status -> {
                List<PreorderHold> open = holds.findByOrderReferenceForUpdate(reference).stream()
                        .filter(h -> h.getStatus() == PreorderHoldStatus.CONFIRMED).toList();
                if (open.isEmpty()) {
                    return false;
                }
                Map<Long, Integer> lines = new LinkedHashMap<>();
                for (ReservationResult.Allocation held : stock.allocations(reference)) {
                    lines.merge(held.variantId(), held.quantity(), Integer::sum);
                }
                open.forEach(h -> lines.merge(h.getVariantId(), h.getQuantity(), Integer::sum));
                stock.release(reference, "Choosing batches again with the pre-ordered units");
                stock.reserve(reference, lines.entrySet().stream()
                        .map(e -> new ReservationLine(e.getKey(), e.getValue())).toList());
                stock.confirm(reference);
                Instant now = Instant.now(clock);
                open.forEach(h -> h.allocated(now));
                log.info("Pre-order {} now has its stock", reference);
                return true;
            }));
        } catch (InsufficientStockException ex) {
            return false;
        }
    }
}
