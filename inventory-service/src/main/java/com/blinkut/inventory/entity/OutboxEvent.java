package com.blinkut.inventory.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "outbox_events")
public class OutboxEvent {
    @Id private String eventId;
    private String topic;
    private String partitionKey;
    private String eventType;
    @Column(columnDefinition = "TEXT") private String payload;
    private boolean published = false;
    private Instant createdAt = Instant.now();

    public OutboxEvent() {}
    public OutboxEvent(String eventId, String topic, String partitionKey, String eventType, String payload) {
        this.eventId = eventId; this.topic = topic; this.partitionKey = partitionKey;
        this.eventType = eventType; this.payload = payload;
    }
    public String getEventId() { return eventId; }
    public String getTopic() { return topic; }
    public String getPartitionKey() { return partitionKey; }
    public String getEventType() { return eventType; }
    public String getPayload() { return payload; }
    public boolean isPublished() { return published; }
    public void setPublished(boolean published) { this.published = published; }
    public Instant getCreatedAt() { return createdAt; }
}
