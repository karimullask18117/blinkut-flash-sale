package com.blinkut.common.events;

import java.time.Instant;
import java.util.UUID;

public record DomainEvent(
    String eventId,
    String eventType,
    String aggregateKey,
    String correlationId,
    Instant occurredAt,
    String payloadJson
) {
    public static DomainEvent create(String eventType, String aggregateKey, String correlationId, String payloadJson) {
        return new DomainEvent(
            UUID.randomUUID().toString(),
            eventType,
            aggregateKey,
            correlationId != null ? correlationId : UUID.randomUUID().toString(),
            Instant.now(),
            payloadJson
        );
    }
}
