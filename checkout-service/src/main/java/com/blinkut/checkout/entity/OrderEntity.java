package com.blinkut.checkout.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "orders", uniqueConstraints = @UniqueConstraint(columnNames = {"idempotencyKey"}))
public class OrderEntity {
    @Id private String id;
    private String reservationId;
    private String idempotencyKey;
    private String status;
    private Instant createdAt = Instant.now();
    private Instant updatedAt = Instant.now();

    public OrderEntity() {}
    public OrderEntity(String id, String reservationId, String idempotencyKey, String status) {
        this.id = id; this.reservationId = reservationId; this.idempotencyKey = idempotencyKey; this.status = status;
    }
    public String getId() { return id; }
    public String getReservationId() { return reservationId; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getStatus() { return status; }
    public void setStatus(String status) {
        this.status = status;
        this.updatedAt = Instant.now();
    }
    public Instant getCreatedAt() { return createdAt; }
}
