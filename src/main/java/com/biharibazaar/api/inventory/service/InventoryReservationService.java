package com.biharibazaar.api.inventory.service;

import java.time.Instant;
import java.util.List;

/**
 * Stock holds for orders. The order module calls {@link #reserve} at checkout, {@link #confirm} after
 * payment, {@link #consume} on dispatch and {@link #release} on cancellation. Unconfirmed holds expire
 * after {@code app.inventory.reservation-ttl}.
 */
public interface InventoryReservationService {

    /**
     * Reserves every line FEFO across sellable batches, all or nothing. Calling again for the same order
     * returns the existing reservation.
     *
     * @throws InsufficientStockException when any line cannot be covered
     */
    ReservationResult reserve(String orderReference, List<ReservationLine> lines);

    /**
     * Payment received: keeps the hold until dispatch (no expiry).
     */
    void confirm(String orderReference);

    /**
     * Returns held stock to sale. Idempotent.
     */
    void release(String orderReference, String reason);

    /**
     * Stock left the warehouse: reserved units are deducted from on-hand (SHIP movements).
     */
    void consume(String orderReference);

    /**
     * Releases unconfirmed holds past their expiry; used by the scheduled job.
     *
     * @return number of orders whose holds were released
     */
    int releaseExpired(Instant now);
}
