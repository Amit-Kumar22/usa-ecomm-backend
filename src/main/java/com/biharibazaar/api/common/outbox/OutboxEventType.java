package com.biharibazaar.api.common.outbox;

/**
 * Registers an event that can go through the outbox. The stored name must stay the same even if the
 * class is renamed. Each module declares its types as beans.
 */
public record OutboxEventType(String name, Class<?> eventClass) {
}
