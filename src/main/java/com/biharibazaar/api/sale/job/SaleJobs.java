package com.biharibazaar.api.sale.job;

import com.biharibazaar.api.sale.service.SaleRunner;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;

/**
 * Starts and ends sales on time. ShedLock makes it run once across instances.
 */
@Component
@RequiredArgsConstructor
public class SaleJobs {

    private final SaleRunner runner;
    private final Clock clock;

    @Scheduled(fixedDelayString = "${app.sale.check-every:PT1M}", initialDelayString = "PT20S")
    @SchedulerLock(name = "sale.runDue", lockAtMostFor = "PT5M", lockAtLeastFor = "PT5S")
    public void runDueSales() {
        runner.runDue(Instant.now(clock));
    }
}
