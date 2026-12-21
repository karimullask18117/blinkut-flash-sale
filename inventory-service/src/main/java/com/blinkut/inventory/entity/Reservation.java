package com.blinkut.inventory.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "reservations")
public class Reservation {
    @Id private String reservationId;
    private String storeId;
    private String productId;
    private int qty;
    private String status;
    private Instant expiresAt;
    private Instant createdAt;

    public Reservation() {}
    public Reservation(String reservationId, String storeId, String productId, int qty, Instant expiresAt) {
        this.reservationId = reservationId; this.storeId = storeId; this.productId = productId;
        this.qty = qty; this.status = "RESERVED"; this.expiresAt = expiresAt; this.createdAt = Instant.now();
    }
    public String getReservationId() { return reservationId; }
    public String getStoreId() { return storeId; }
    public String getProductId() { return productId; }
    public int getQty() { return qty; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getExpiresAt() { return expiresAt; }
}
