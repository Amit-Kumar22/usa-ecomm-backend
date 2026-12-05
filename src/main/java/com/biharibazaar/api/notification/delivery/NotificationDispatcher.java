package com.biharibazaar.api.notification.delivery;

import com.biharibazaar.api.common.crypto.FieldEncryptor;
import com.biharibazaar.api.config.AsyncConfig;
import com.biharibazaar.api.notification.config.NotificationProperties;
import com.biharibazaar.api.notification.domain.Notification;
import com.biharibazaar.api.notification.domain.NotificationChannel;
import com.biharibazaar.api.notification.domain.NotificationStatus;
import com.biharibazaar.api.notification.repository.NotificationRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Sends queued messages. A message is claimed under a row lock before it is sent, so the job and the
 * immediate send after a commit never deliver it twice. Sending happens outside any transaction.
 * Temporary failures are tried again after {@code retryBase × 2^(attempt-1)}, at most {@code retryMax}
 * apart, until {@code maxAttempts}.
 */
@Slf4j
@Component
public class NotificationDispatcher {

    private static final List<NotificationStatus> DUE = List.of(NotificationStatus.PENDING, NotificationStatus.SENDING);

    private final NotificationRepository repository;
    private final FieldEncryptor encryptor;
    private final NotificationProperties.Delivery settings;
    private final Map<NotificationChannel, ChannelSender> senders;
    private final TaskExecutor executor;
    private final TransactionTemplate transactions;
    private final Clock clock;

    public NotificationDispatcher(NotificationRepository repository, FieldEncryptor encryptor,
                                  NotificationProperties properties, List<ChannelSender> senders,
                                  @Qualifier(AsyncConfig.NOTIFICATION_EXECUTOR) TaskExecutor executor,
                                  PlatformTransactionManager transactionManager, Clock clock) {
        this.repository = repository;
        this.encryptor = encryptor;
        this.settings = properties.delivery();
        this.senders = senders.stream().collect(Collectors.toMap(ChannelSender::channel, Function.identity(),
                (a, b) -> a, () -> new EnumMap<>(NotificationChannel.class)));
        this.executor = executor;
        this.transactions = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /**
     * Sends freshly queued messages straight away, on the notification executor.
     */
    public void dispatchSoon(List<Long> ids) {
        List<Long> copy = List.copyOf(ids);
        executor.execute(() -> copy.forEach(this::dispatch));
    }

    /**
     * One batch of due messages; called by the job.
     *
     * @return how many were attempted
     */
    public int dispatchDue() {
        List<Long> ids = repository.findDueIds(DUE, clock.instant(), PageRequest.of(0, settings.batchSize()));
        ids.forEach(this::dispatch);
        return ids.size();
    }

    /**
     * Claims, sends and records one message. Does nothing if it is not due (already sent, or claimed by
     * another sender).
     */
    public void dispatch(Long id) {
        Optional<OutgoingMessage> claimed;
        try {
            claimed = Optional.ofNullable(transactions.execute(status -> claim(id)));
        } catch (RuntimeException ex) {
            log.error("Notification {} could not be claimed", id, ex);
            return;
        }
        if (claimed.isEmpty()) {
            return;
        }
        OutgoingMessage message = claimed.get();
        ChannelSender sender = senders.get(message.channel());
        try {
            DeliveryOutcome outcome = sender.send(message);
            transactions.executeWithoutResult(status -> repository.findByIdForUpdate(id)
                    .filter(notification -> notification.getStatus() == NotificationStatus.SENDING)
                    .ifPresent(notification -> {
                        if (outcome.sent()) {
                            notification.sent(clock.instant());
                        } else {
                            notification.skipped(outcome.reason());
                        }
                    }));
            log.info("Notification {} ({} {}) {}", message.publicId(), message.template(), message.channel(),
                    outcome.sent() ? "sent" : "skipped: " + outcome.reason());
        } catch (DeliveryException ex) {
            failed(id, message, ex.getMessage(), ex.isPermanent());
        } catch (RuntimeException ex) {
            log.error("Notification {} failed unexpectedly", message.publicId(), ex);
            failed(id, message, ex.getClass().getSimpleName() + ": " + ex.getMessage(), false);
        }
    }

    private OutgoingMessage claim(Long id) {
        Instant now = clock.instant();
        Notification notification = repository.findByIdForUpdate(id).filter(candidate -> candidate.isDue(now)).orElse(null);
        if (notification == null) {
            return null;
        }
        if (notification.getContent() == null) {
            notification.skipped("Content no longer available");
            return null;
        }
        notification.claim(now, settings.sendingLease());
        return new OutgoingMessage(notification.getId(), notification.getPublicId(), notification.getChannel(),
                notification.getTemplate(), notification.getUserId(), notification.getRecipient(),
                notification.getSubject(), encryptor.decrypt(notification.getContent()));
    }

    private void failed(Long id, OutgoingMessage message, String error, boolean permanent) {
        try {
            transactions.executeWithoutResult(status -> repository.findByIdForUpdate(id)
                    .filter(notification -> notification.getStatus() == NotificationStatus.SENDING)
                    .ifPresent(notification -> {
                        Instant retryAt = permanent || notification.getAttempts() >= settings.maxAttempts() ? null
                                : clock.instant().plus(backoff(notification.getAttempts()));
                        notification.failed(error, retryAt);
                        if (retryAt == null) {
                            log.error("Notification {} ({} {}) failed after {} attempt(s): {}", message.publicId(),
                                    message.template(), message.channel(), notification.getAttempts(), error);
                        } else {
                            log.warn("Notification {} ({} {}) failed, retrying at {}: {}", message.publicId(),
                                    message.template(), message.channel(), retryAt, error);
                        }
                    }));
        } catch (RuntimeException ex) {
            log.error("The failure of notification {} could not be recorded; it is retried when its claim expires",
                    message.publicId(), ex);
        }
    }

    /**
     * @param attempts attempts made so far, at least 1
     */
    Duration backoff(int attempts) {
        int doublings = Math.min(Math.max(attempts - 1, 0), 20);
        Duration wait = settings.retryBase().multipliedBy(1L << doublings);
        return wait.compareTo(settings.retryMax()) > 0 ? settings.retryMax() : wait;
    }
}
