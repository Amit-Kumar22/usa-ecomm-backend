package com.biharibazaar.api.payment.job;

import com.biharibazaar.api.payment.service.PaymentEventProcessor;
import com.biharibazaar.api.payment.service.PaymentReconciler;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;

/**
 * ShedLock makes each job run once, even with several application instances.
 */
@Component
@RequiredArgsConstructor
public class PaymentJobs {

    private final PaymentReconciler reconciler;
    private final PaymentEventProcessor eventProcessor;
    private final Clock clock;

    @Scheduled(fixedDelayString = "${app.payment.reconcile-every}", initialDelayString = "PT1M")
    @SchedulerLock(name = "payment.reconcile", lockAtMostFor = "PT30M", lockAtLeastFor = "PT30S")
    public void reconcile() {
        reconciler.reconcile(Instant.now(clock));
    }

    @Scheduled(fixedDelayString = "${app.payment.event-retry-every}", initialDelayString = "PT40S")
    @SchedulerLock(name = "payment.retryEvents", lockAtMostFor = "PT30M", lockAtLeastFor = "PT5S")
    public void retryEvents() {
        eventProcessor.processDue(Instant.now(clock));
    }
}
