package com.biharibazaar.api.notification.job;

import com.biharibazaar.api.notification.config.NotificationProperties;
import com.biharibazaar.api.notification.delivery.NotificationDispatcher;
import com.biharibazaar.api.notification.repository.InAppNotificationRepository;
import com.biharibazaar.api.notification.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;

@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationJobs {

    private static final int PURGE_BATCH = 1000;

    private final NotificationDispatcher dispatcher;
    private final NotificationRepository notificationRepository;
    private final InAppNotificationRepository inAppRepository;
    private final NotificationProperties properties;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    /**
     * Sends what the immediate send missed: retries after failures, and messages queued while the
     * application was stopping.
     */
    @Scheduled(fixedDelayString = "${app.notification.delivery.dispatch-every}", initialDelayString = "PT15S")
    @SchedulerLock(name = "notification.dispatch", lockAtMostFor = "PT10M")
    public void dispatch() {
        int sent;
        int rounds = 0;
        do {
            sent = dispatcher.dispatchDue();
            rounds++;
        } while (sent == properties.delivery().batchSize() && rounds < 20);
    }

    /**
     * Old messages are deleted; their content was already removed once sent.
     */
    @Scheduled(cron = "${app.notification.purge-cron}", zone = "UTC")
    @SchedulerLock(name = "notification.purge", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void purge() {
        Instant cutoff = clock.instant().minus(properties.retention());
        int messages = 0;
        int inbox = 0;
        int deleted;
        do {
            deleted = transactionTemplate.execute(status -> notificationRepository.deleteOlderThan(cutoff, PURGE_BATCH));
            messages += deleted;
        } while (deleted == PURGE_BATCH);
        do {
            deleted = transactionTemplate.execute(status -> inAppRepository.deleteOlderThan(cutoff, PURGE_BATCH));
            inbox += deleted;
        } while (deleted == PURGE_BATCH);
        if (messages + inbox > 0) {
            log.info("Deleted {} old message(s) and {} old in-app notification(s)", messages, inbox);
        }
    }
}
