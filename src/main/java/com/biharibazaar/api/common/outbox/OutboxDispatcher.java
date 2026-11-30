package com.biharibazaar.api.common.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Delivers saved events to the application's {@code @EventListener}s, oldest first. Delivery is at least
 * once: an event is delivered again if a listener fails or the application stops halfway. Listeners run
 * in the delivery transaction.
 */
@Slf4j
@Component
public class OutboxDispatcher {

    private static final int BATCH_SIZE = 100;

    private final OutboxEventRepository repository;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final TransactionTemplate transactions;
    private final Map<String, Class<?>> classes;

    public OutboxDispatcher(OutboxEventRepository repository, ApplicationEventPublisher eventPublisher,
                            ObjectMapper objectMapper, Clock clock, PlatformTransactionManager transactionManager,
                            List<OutboxEventType> types) {
        this.repository = repository;
        this.eventPublisher = eventPublisher;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.transactions = new TransactionTemplate(transactionManager);
        this.classes = types.stream().collect(Collectors.toMap(OutboxEventType::name, OutboxEventType::eventClass));
    }

    @Scheduled(fixedDelayString = "${app.outbox.dispatch-every}", initialDelayString = "PT10S")
    @SchedulerLock(name = "outbox.dispatch", lockAtMostFor = "PT5M")
    public void dispatchDue() {
        for (Long id : repository.findDueIds(Instant.now(clock), PageRequest.of(0, BATCH_SIZE))) {
            try {
                transactions.executeWithoutResult(status -> dispatch(id));
            } catch (RuntimeException ex) {
                log.error("Outbox event {} could not be delivered; it will be tried again", id, ex);
                transactions.executeWithoutResult(status -> repository.findByIdForUpdate(id)
                        .filter(event -> event.getPublishedAt() == null)
                        .ifPresent(event -> event.failed(ex.getClass().getSimpleName() + ": " + ex.getMessage(),
                                Instant.now(clock))));
            }
        }
    }

    private void dispatch(Long id) {
        OutboxEvent event = repository.findByIdForUpdate(id).orElseThrow();
        if (event.getPublishedAt() != null) {
            return;
        }
        Class<?> type = classes.get(event.getEventType());
        if (type == null) {
            throw new IllegalStateException("Unknown outbox event type " + event.getEventType());
        }
        try {
            eventPublisher.publishEvent(objectMapper.readValue(event.getPayload(), type));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not read outbox event " + event.getPublicId(), ex);
        }
        event.published(Instant.now(clock));
    }
}
