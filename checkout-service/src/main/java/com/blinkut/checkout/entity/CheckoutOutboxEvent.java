package com.blinkut.checkout.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "checkout_outbox_events")
public class CheckoutOutboxEvent {
    @Id
    private String eventId;
    private String topic;
    private String partitionKey;
    private String eventType;
    @Column(columnDefinition = "TEXT")
    private String payload;
    private boolean published;
    private Instant createdAt = Instant.now();

    public CheckoutOutboxEvent() {
    }

    public CheckoutOutboxEvent(String eventId, String topic, String partitionKey, String eventType, String payload) {
        this.eventId = eventId;
        this.topic = topic;
        this.partitionKey = partitionKey;
        this.eventType = eventType;
        this.payload = payload;
    }

    public String getEventId() {
        return eventId;
    }

    public String getTopic() {
        return topic;
    }

    public String getPartitionKey() {
        return partitionKey;
    }

    public String getEventType() {
        return eventType;
    }

    public String getPayload() {
        return payload;
    }

    public boolean isPublished() {
        return published;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setPublished(boolean published) {
        this.published = published;
    }
}
