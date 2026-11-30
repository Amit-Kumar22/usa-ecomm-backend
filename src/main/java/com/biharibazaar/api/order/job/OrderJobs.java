package com.biharibazaar.api.order.job;

import com.biharibazaar.api.common.idempotency.IdempotencyRecordRepository;
import com.biharibazaar.api.order.service.OrderExpiryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/**
 * Order housekeeping. ShedLock makes each job run once, even with several application instances.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderJobs {

    private final OrderExpiryService expiryService;
    private final IdempotencyRecordRepository idempotencyRepository;
    private final Clock clock;

    @Scheduled(fixedDelayString = "${app.order.expire-unpaid-every}", initialDelayString = "PT15S")
    @SchedulerLock(name = "order.expireUnpaid", lockAtMostFor = "PT5M", lockAtLeastFor = "PT5S")
    public void expireUnpaidOrders() {
        expiryService.expireDue(Instant.now(clock));
    }

    @Scheduled(cron = "${app.order.purge-keys-cron}", zone = "UTC")
    @SchedulerLock(name = "order.purgeIdempotencyKeys", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    @Transactional
    public void purgeIdempotencyKeys() {
        int deleted = idempotencyRepository.deleteExpired(Instant.now(clock));
        if (deleted > 0) {
            log.info("Deleted {} expired idempotency key(s)", deleted);
        }
    }
}
