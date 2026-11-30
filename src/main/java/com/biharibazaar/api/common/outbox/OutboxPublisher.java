package com.biharibazaar.api.common.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Saves an event in the caller's transaction, so it is delivered if and only if that change commits.
 */
@Component
public class OutboxPublisher {

    private final OutboxEventRepository repository;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final Map<Class<?>, String> names;

    public OutboxPublisher(OutboxEventRepository repository, ObjectMapper objectMapper, Clock clock,
                           List<OutboxEventType> types) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.names = types.stream().collect(Collectors.toMap(OutboxEventType::eventClass, OutboxEventType::name));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(String aggregateId, Object event) {
        String name = names.get(event.getClass());
        if (name == null) {
            throw new IllegalArgumentException(event.getClass() + " is not a registered outbox event");
        }
        try {
            repository.save(new OutboxEvent(name, aggregateId, objectMapper.writeValueAsString(event), Instant.now(clock)));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialise " + name, ex);
        }
    }
}
