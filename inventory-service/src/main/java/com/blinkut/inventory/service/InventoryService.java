package com.blinkut.inventory.service;

import com.blinkut.inventory.entity.InventoryItem;
import com.blinkut.inventory.entity.OutboxEvent;
import com.blinkut.inventory.entity.Reservation;
import com.blinkut.inventory.repository.InventoryRepository;
import com.blinkut.inventory.repository.OutboxRepository;
import com.blinkut.inventory.repository.ReservationRepository;
import org.springframework.kafka.core.KafkaTemplate;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.TimeUnit;

@Service
public class InventoryService {
    private static final Logger log = LoggerFactory.getLogger(InventoryService.class);
    private static final int RESERVATION_TTL_MINUTES = 5;
    private final InventoryRepository inventoryRepo;
    private final ReservationRepository reservationRepo;
    private final OutboxRepository outboxRepo;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public InventoryService(InventoryRepository inventoryRepo, ReservationRepository reservationRepo,
                            OutboxRepository outboxRepo, KafkaTemplate<String, String> kafkaTemplate,
                            ObjectMapper objectMapper) {
        this.inventoryRepo = inventoryRepo; this.reservationRepo = reservationRepo;
        this.outboxRepo = outboxRepo; this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void seedStock(String storeId, String productId, int stock) {
        InventoryItem item = inventoryRepo.findForUpdate(storeId, productId)
                .orElseGet(() -> new InventoryItem(storeId, productId, 0));
        item.setAvailableStock(stock);
        item.setReservedStock(0);
        inventoryRepo.save(item);
        writeOutbox(storeId, productId, "InventorySeeded",
                String.format("{\"store_id\":\"%s\",\"product_id\":\"%s\",\"available_stock\":%d}", storeId, productId, stock));
    }

    @Transactional
    public String reserve(String storeId, String productId, int qty) {
        if (qty <= 0) throw new IllegalArgumentException("qty must be > 0");
        InventoryItem item = inventoryRepo.findForUpdate(storeId, productId)
                .orElseThrow(() -> new IllegalStateException("SOLD_OUT"));
        if (item.getAvailableStock() < qty) throw new IllegalStateException("SOLD_OUT");

        item.setAvailableStock(item.getAvailableStock() - qty);
        item.setReservedStock(item.getReservedStock() + qty);
        inventoryRepo.save(item);

        String reservationId = UUID.randomUUID().toString();
        reservationRepo.save(new Reservation(reservationId, storeId, productId, qty,
                Instant.now().plus(RESERVATION_TTL_MINUTES, ChronoUnit.MINUTES)));
        writeOutbox(storeId, productId, "InventoryReserved",
                String.format("{\"reservation_id\":\"%s\",\"store_id\":\"%s\",\"product_id\":\"%s\",\"qty\":%d,\"available_stock\":%d}",
                        reservationId, storeId, productId, qty, item.getAvailableStock()));
        return reservationId;
    }

    @Transactional
    public boolean confirm(String reservationId) {
        Reservation res = reservationRepo.findByIdForUpdate(reservationId).orElse(null);
        if (res == null) return false;
        if ("CONFIRMED".equals(res.getStatus())) return true;
        if (!"RESERVED".equals(res.getStatus())) return false;
        InventoryItem item = inventoryRepo.findForUpdate(res.getStoreId(), res.getProductId()).orElseThrow();
        item.setReservedStock(Math.max(0, item.getReservedStock() - res.getQty()));
        inventoryRepo.save(item);
        res.setStatus("CONFIRMED");
        reservationRepo.save(res);
        writeOutbox(res.getStoreId(), res.getProductId(), "InventoryConfirmed",
                String.format("{\"reservation_id\":\"%s\",\"store_id\":\"%s\",\"product_id\":\"%s\",\"qty\":%d,\"available_stock\":%d}",
                        reservationId, res.getStoreId(), res.getProductId(), res.getQty(), item.getAvailableStock()));
        return true;
    }

    public String reservationStatus(String reservationId) {
        Reservation reservation = reservationRepo.findById(reservationId)
                .orElseThrow(() -> new IllegalArgumentException("Reservation not found"));
        return reservation.getStatus();
    }

    @Transactional
    public boolean release(String reservationId, String newStatus) {
        Reservation res = reservationRepo.findByIdForUpdate(reservationId).orElse(null);
        if (res == null) return false;
        if ("RELEASED".equals(res.getStatus()) || "EXPIRED".equals(res.getStatus())) return true;
        if ("CONFIRMED".equals(res.getStatus())) return false;
        InventoryItem item = inventoryRepo.findForUpdate(res.getStoreId(), res.getProductId()).orElseThrow();
        item.setReservedStock(Math.max(0, item.getReservedStock() - res.getQty()));
        item.setAvailableStock(item.getAvailableStock() + res.getQty());
        inventoryRepo.save(item);
        res.setStatus(newStatus);
        reservationRepo.save(res);
        writeOutbox(res.getStoreId(), res.getProductId(), "InventoryReleased",
                String.format("{\"reservation_id\":\"%s\",\"store_id\":\"%s\",\"product_id\":\"%s\",\"qty\":%d,\"available_stock\":%d}",
                        reservationId, res.getStoreId(), res.getProductId(), res.getQty(), item.getAvailableStock()));
        return true;
    }

    // Bonus: Nearest/alternate store with available stock
    public List<Map<String, Object>> findAlternateStores(String productId, int minQty) {
        return inventoryRepo.findByProductIdAndAvailableStockGreaterThanOrderByAvailableStockDesc(productId, minQty - 1)
                .stream()
                .map(i -> Map.<String, Object>of("store_id", i.getStoreId(), "available_stock", i.getAvailableStock()))
                .toList();
    }

    // M4: Replay all outbox events to Kafka
    public int replayAllOutbox() {
        List<OutboxEvent> all = outboxRepo.findAllByOrderByCreatedAtAsc();
        for (OutboxEvent event : all) {
            kafkaTemplate.send(event.getTopic(), event.getPartitionKey(), event.getPayload());
        }
        return all.size();
    }

    private void writeOutbox(String storeId, String productId, String eventType, String payload) {
        try {
            String eventId = UUID.randomUUID().toString();
            ObjectNode event = objectMapper.readTree(payload).deepCopy();
            event.put("event_id", eventId);
            event.put("event_type", eventType);
            event.put("aggregate_key", storeId + ":" + productId);
            event.put("occurred_at", Instant.now().toString());
            outboxRepo.save(new OutboxEvent(eventId, "inventory.events",
                    storeId + ":" + productId, eventType, objectMapper.writeValueAsString(event)));
        } catch (Exception e) {
            throw new IllegalStateException("Could not serialize inventory outbox event", e);
        }
    }

    @Scheduled(fixedDelay = 1000)
    @Transactional
    public void publishOutbox() {
        for (OutboxEvent event : outboxRepo.findTop100ByPublishedFalseOrderByCreatedAtAsc()) {
            try {
                kafkaTemplate.send(event.getTopic(), event.getPartitionKey(), event.getPayload())
                        .get(2, TimeUnit.SECONDS);
                event.setPublished(true);
                outboxRepo.save(event);
            } catch (Exception e) {
                log.error("Failed to publish inventory outbox event {}", event.getEventId(), e);
                break;
            }
        }
    }

    @Scheduled(fixedDelay = 5000)
    @Transactional
    public void expireReservations() {
        for (Reservation res : reservationRepo.findByStatusAndExpiresAtBefore("RESERVED", Instant.now())) {
            release(res.getReservationId(), "EXPIRED");
        }
    }
}
