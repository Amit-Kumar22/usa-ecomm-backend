package com.biharibazaar.api.inventory.job;

import com.biharibazaar.api.inventory.repository.StockBatchRepository;
import com.biharibazaar.api.inventory.service.InventoryAlertService;
import com.biharibazaar.api.inventory.service.InventoryReservationService;
import com.biharibazaar.api.inventory.service.SellabilityPolicy;
import com.biharibazaar.api.inventory.service.StockBatchService;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Inventory housekeeping. Each job holds a ShedLock row in MySQL while it runs, so with several
 * application instances it still runs exactly once per trigger. Scheduling is switched on by
 * {@code app.inventory.jobs.enabled}; the methods can also be invoked directly. They return nothing
 * because ShedLock skips the call (returning null) when another instance holds the lock.
 */
@Slf4j
@Component
public class InventoryJobs {

    private static final int EXPIRE_BATCH_SIZE = 200;

    private final InventoryReservationService reservationService;
    private final StockBatchRepository batchRepository;
    private final StockBatchService batchService;
    private final InventoryAlertService alertService;
    private final SellabilityPolicy sellabilityPolicy;
    private final Clock clock;
    private final TransactionTemplate transactions;

    public InventoryJobs(InventoryReservationService reservationService, StockBatchRepository batchRepository,
                         StockBatchService batchService, InventoryAlertService alertService,
                         SellabilityPolicy sellabilityPolicy, Clock clock, PlatformTransactionManager transactionManager) {
        this.reservationService = reservationService;
        this.batchRepository = batchRepository;
        this.batchService = batchService;
        this.alertService = alertService;
        this.sellabilityPolicy = sellabilityPolicy;
        this.clock = clock;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    @Scheduled(fixedDelayString = "${app.inventory.jobs.release-expired-every}", initialDelayString = "PT30S")
    @SchedulerLock(name = "inventory.releaseExpiredReservations", lockAtMostFor = "PT5M", lockAtLeastFor = "PT5S")
    public void releaseExpiredReservations() {
        reservationService.releaseExpired(Instant.now(clock));
    }

    @Scheduled(cron = "${app.inventory.jobs.mark-expired-cron}", zone = "${app.inventory.business-time-zone}")
    @SchedulerLock(name = "inventory.markExpiredBatches", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void markExpiredBatches() {
        int expired = 0;
        List<Long> ids;
        do {
            ids = batchRepository.findIdsToExpire(sellabilityPolicy.today(), PageRequest.of(0, EXPIRE_BATCH_SIZE));
            for (Long id : ids) {
                transactions.executeWithoutResult(status -> batchService.expire(id));
                expired++;
            }
        } while (ids.size() == EXPIRE_BATCH_SIZE);
        if (expired > 0) {
            log.info("Marked {} batch(es) as expired", expired);
        }
    }

    @Scheduled(cron = "${app.inventory.jobs.daily-alert-cron}", zone = "${app.inventory.business-time-zone}")
    @SchedulerLock(name = "inventory.dailyAlerts", lockAtMostFor = "PT30M", lockAtLeastFor = "PT5M")
    public void sendDailyAlerts() {
        alertService.sendDailyAlert();
    }
}
