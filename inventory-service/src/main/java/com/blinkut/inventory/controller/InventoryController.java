package com.blinkut.inventory.controller;

import com.blinkut.inventory.service.InventoryService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.concurrent.Semaphore;

@RestController
@RequestMapping("/api")
public class InventoryController {
    private final InventoryService inventoryService;
    private final Semaphore loadShedder = new Semaphore(500);

    @Value("${EVAL_MODE:true}")
    private boolean evalMode;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @PostMapping("/eval/setup")
    public ResponseEntity<?> evalSetup(@RequestBody Map<String, Object> body) {
        if (!evalMode) return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", "EVAL_MODE disabled"));
        String storeId = String.valueOf(body.get("store_id"));
        String productId = String.valueOf(body.get("product_id"));
        int stock = ((Number) body.get("stock")).intValue();
        int usersCount = body.get("users") instanceof Number n ? n.intValue() : 10;
        inventoryService.seedStock(storeId, productId, stock);
        List<Map<String, String>> users = new ArrayList<>();
        for (int i = 1; i <= usersCount; i++) {
            users.add(Map.of("id", "user-" + i, "token", "tok_" + UUID.randomUUID().toString().replace("-", "")));
        }
        return ResponseEntity.ok(Map.of("users", users));
    }

    @PostMapping("/cart/reserve")
    public ResponseEntity<?> reserve(@RequestBody Map<String, Object> body) {
        if (body == null || !(body.get("store_id") instanceof String storeId) ||
                storeId.isBlank() || !(body.get("product_id") instanceof String productId) ||
                productId.isBlank() || !(body.get("qty") instanceof Number qtyValue) ||
                qtyValue.intValue() <= 0) {
            return ResponseEntity.badRequest().body(Map.of("error", "store_id, product_id and positive qty are required"));
        }
        if (!loadShedder.tryAcquire()) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .header("Retry-After", "2")
                    .body(Map.of("error", "Server busy, please retry"));
        }
        try {
            int qty = qtyValue.intValue();
            return ResponseEntity.ok(Map.of("reservation_id", inventoryService.reserve(storeId, productId, qty)));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "Sold out"));
        } finally {
            loadShedder.release();
        }
    }

    // M4: Replay endpoint
    @PostMapping("/internal/outbox/replay")
    public ResponseEntity<?> replayOutbox() {
        return ResponseEntity.ok(Map.of("replayed", inventoryService.replayAllOutbox()));
    }

    // Bonus: Nearest/alternate store lookup
    @GetMapping("/inventory/alternates/{productId}")
    public ResponseEntity<?> alternates(@PathVariable String productId, @RequestParam(defaultValue = "1") int qty) {
        return ResponseEntity.ok(inventoryService.findAlternateStores(productId, qty));
    }

    @PostMapping("/internal/reservations/{reservationId}/confirm")
    public ResponseEntity<?> confirm(@PathVariable String reservationId) {
        return inventoryService.confirm(reservationId)
                ? ResponseEntity.ok(Map.of("status", "CONFIRMED"))
                : ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "Cannot confirm"));
    }

    @GetMapping("/internal/reservations/{reservationId}")
    public ResponseEntity<?> reservationStatus(@PathVariable String reservationId) {
        try {
            return ResponseEntity.ok(Map.of("status", inventoryService.reservationStatus(reservationId)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @PostMapping("/internal/reservations/{reservationId}/release")
    public ResponseEntity<?> release(@PathVariable String reservationId) {
        return inventoryService.release(reservationId, "RELEASED")
                ? ResponseEntity.ok(Map.of("status", "RELEASED"))
                : ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "Cannot release"));
    }
}
